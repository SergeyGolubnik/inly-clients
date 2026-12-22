/*
 * SimpleChatActions.kt
 * Inly Android · Общение · Простой режим
 *
 * Что делает: меняет избранное и запускает аудиозвонок с карточки.
 * Зачем: после запроса микрофона повторно проверяет именно выбранный контакт.
 * Связи: ChatsViewModel, ChatPreferences, CallLauncher.
 */

package chat.inly.messenger.features.communication.chats

import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.call.CallLauncher
import chat.inly.messenger.services.call.CallPlacement
import chat.inly.messenger.services.call.CallState
import chat.inly.messenger.services.communication.CommunicationService
import chat.inly.messenger.services.groupcall.GroupCallState
import chat.inly.messenger.services.messages.ChatPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Намерения простого режима на время жизни вкладки чатов.
 *
 * @property preferences избранные на этом телефоне.
 * @property communication контакты для проверки непосредственно перед вызовом.
 * @property callLauncher штатный запуск вызова из экрана набора.
 * @property personalCall состояние личного звонка.
 * @property groupCall состояние своей комнаты.
 * @property scope время жизни вкладки чатов.
 */
internal class SimpleChatActions(
    private val preferences: ChatPreferences,
    private val communication: CommunicationService,
    private val callLauncher: CallLauncher,
    private val personalCall: StateFlow<CallState>,
    private val groupCall: StateFlow<GroupCallState>?,
    private val scope: CoroutineScope,
) {
    /** В чужой активной комнате я могу не участвовать, тогда личный вызов по-прежнему доступен. */
    val available = combine(personalCall, groupCall ?: flowOf(null), ::canStart).distinctUntilChanged()

    /** Входящий или уже начатый разговор занимает кнопку. */
    private fun canStart(personal: CallState, group: GroupCallState?): Boolean =
        !personal.phase.isLive && group?.busy != true

    /** Выбор в простом режиме не меняет порядок обычного списка и не расходует закрепы. */
    fun select(id: String, favorite: Boolean) {
        preferences.setFavorite(id, favorite)
    }

    /** Повторяем проверку адресата после ответа на запрос микрофона: строка уже могла исчезнуть. */
    fun call(id: String) {
        if (!canStart(personalCall.value, groupCall?.value)) return
        if (GroupChat.isGroup(id)) return
        // Проверяем текущее состояние, а не сохранённую при касании карточку.
        val prefs = preferences.prefs.value
        if (!prefs.simpleMode || id !in prefs.favorites || id in prefs.archivedChats) return
        // Как и у кнопки в чате, звонок недоступен удалённому или заблокированному контакту.
        val contact = communication.state.value.contacts.firstOrNull { it.id == id } ?: return
        if (!contact.deleted && !contact.blocked) {
            scope.launch { callLauncher.place(CallPlacement(CallTarget.Contact(id))) }
        }
    }
}
