/*
 * ChatArrival.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: отправляет выбранную в шапке фразу в открытый чат, не меняя поле ввода и ответ.
 * Зачем: меню могло остаться открытым при смене чата, блокировке контакта или выходе из группы.
 * Связи: ChatViewModel, ChatHeaderActions, MessagesService (C-0113).
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.groups.GroupEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Быстрые сообщения текущего чата.
 *
 * @property ctx состояние и зависимости этого чата.
 */
internal class ChatArrival(private val ctx: ChatContext) {
    /** Только видимый чат может принять действие из меню. */
    var visible: Boolean = false

    /** За время закрытия меню принимаем только одно нажатие. */
    private var sending: Job? = null

    /** [target] взят из состояния шапки при выборе, [phrase] — фраза на языке отправителя без времени. */
    fun send(target: String, phrase: String) {
        if (!visible || target != ctx.contactId) return
        if (sending?.isActive == true || !available()) return
        sending = ctx.scope.launch {
            ctx.deps.messages.sendArrival(phrase, target)
            delay(DOUBLE_TAP_MS)
        }
    }

    /** Проверяем право писать заново, в том числе если шапка ещё не успела обновиться. */
    private fun available(): Boolean {
        if (!ctx.env.messagesEnabled()) return false
        if (GroupChat.isGroup(ctx.contactId)) {
            return ctx.deps.groups?.groups?.value.orEmpty().any { it.allowsArrival(ctx.contactId) }
        }
        return ctx.deps.communication.state.value.contacts.any {
            it.id == ctx.contactId && !it.blocked && !it.deleted
        }
    }

    /** Интервал защиты от двойного касания. */
    private companion object {
        /** Полсекунды на следующую попытку. */
        const val DOUBLE_TAP_MS = 500L
    }
}

/** В группе должен быть хотя бы один получатель кроме отправителя. */
internal fun GroupEntry.allowsArrival(chatKey: String): Boolean =
    group.chatKey == chatKey && !group.isChannel && group.memberCount > 1
