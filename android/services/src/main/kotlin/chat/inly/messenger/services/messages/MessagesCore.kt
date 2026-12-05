/*
 * MessagesCore.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: общая основа классов сообщений: зависимости, живое состояние (печатает, в сети, синхронизация),
 * открытый чат, итоговое состояние для экранов и вспомогательные операции (id, время, аналитика).
 * Зачем: синхронизация, отправка, действия и вложения — отдельные небольшие классы (предел класса в detekt), но
 * работают с одной историей и одним состоянием.
 * Связи: создаёт BackendMessagesService; пользуются MessagesSyncer, MessageSenderImpl, MessageActionsImpl,
 * AttachmentTransfersImpl.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.MessagesTuning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Общая основа сообщений.
 *
 * @property parts зависимости.
 * @property scope область приложения: в ней живёт итоговое состояние и фоновые задачи.
 * @property channel канал устройства; `null` — тесты и превью без сети.
 */
internal class MessagesCore(val parts: MessagesParts, val scope: CoroutineScope, val channel: DeviceChannel? = null) {
    /** Живое состояние. */
    private val runtime = MutableStateFlow(MessagesRuntime())

    /** Чат, открытый на экране: его входящие сразу «прочитаны». */
    @Volatile
    var openChatId: String? = null

    /** Когда последний раз ушло «печатает…» по чату, секунды монотонных часов телефона в миллисекундах. */
    private val typingSentAt = mutableMapOf<String, Long>()

    /** Состояние для экранов: история и живое состояние вместе. */
    val state: StateFlow<MessagesState> = combine(parts.store.chats, runtime) { chats, live ->
        MessagesState(chats, live.typing, live.presence, live.isSyncing)
    }.stateIn(scope, SharingStarted.Eagerly, MessagesState(parts.store.chats.value))

    /** «Печатает…» [on] собеседнику чата [contactId]; включение — не чаще раза в три секунды. */
    fun signalTyping(contactId: String, on: Boolean) {
        // Миллисекунды по часам телефона для пауз между сигналами.
        val nowMillis = parts.wallClock.nowEpochSeconds() * MILLIS_PER_SECOND
        synchronized(typingSentAt) {
            // Когда ушёл прошлый сигнал.
            val last = typingSentAt[contactId]
            if (on && last != null && nowMillis - last < MessagesTuning.TYPING_THROTTLE_MILLIS) return
            if (on) typingSentAt[contactId] = nowMillis else typingSentAt.remove(contactId)
        }
        // Группа (C-0051): ключ чата g:<id> — кадр с group_id, сервер разошлёт участникам.
        val target = GroupChat.groupId(contactId)?.let { "\"group_id\":\"$it\"" } ?: "\"contact_id\":\"$contactId\""
        channel?.send("""{"type":"typing",$target,"on":$on}""")
    }

    /** Живое состояние сейчас. */
    fun runtimeSnapshot(): MessagesRuntime = runtime.value

    /** Меняет живое состояние. */
    fun updateRuntime(change: (MessagesRuntime) -> MessagesRuntime) {
        runtime.update(change)
    }

    /** Новый ключ идемпотентности — он же id своего сообщения до ответа сервера. */
    fun newClientId(): String = UUID.randomUUID().toString().lowercase()

    /** Секунды с 1970 года по часам телефона. */
    fun now(): Long = parts.wallClock.nowEpochSeconds()

    /** Значения основы. */
    private companion object {
        /** Миллисекунд в секунде. */
        const val MILLIS_PER_SECOND = 1_000L
    }
}
