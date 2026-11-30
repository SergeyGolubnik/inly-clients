/*
 * ChatMessageMenu.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: действия меню сообщения, которым не нужно окно: реакция, копировать, закрепить и открепить, повторить
 * отправку.
 * Зачем: меню по долгому касанию «как в WhatsApp»; одно место для действий без окна.
 * Связи: ChatContext, MessagesService; пользуется ChatViewModel; аналог на iOS — ContactChatViewModel+Messages.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.features.communication.chat.model.ChatRequest
import kotlinx.coroutines.launch

/**
 * Действия меню сообщения.
 *
 * @property ctx основа контроллеров.
 */
public class ChatMessageMenu internal constructor(private val ctx: ChatContext) {
    /** Реакция на сообщение; та же ещё раз снимает её. */
    public fun onReact(row: ChatMessageRow, emoji: String) {
        ctx.scope.launch { ctx.deps.messages.react(row.id, ctx.contactId, emoji) }
    }

    /** «Копировать»: текст сообщения в буфер обмена. */
    public fun onCopy(row: ChatMessageRow) {
        row.copyText?.let { ctx.request(ChatRequest.CopyText(it)) }
    }

    /** Закрепить или открепить сообщение: закреп общий для пары. */
    public fun onTogglePin(row: ChatMessageRow) {
        ctx.scope.launch { ctx.deps.messages.pin(row.id, ctx.contactId, pinned = !row.isPinned) }
    }

    /** Открепить сообщение [messageId] с плашки закрепа. */
    public fun onUnpin(messageId: String) {
        ctx.scope.launch { ctx.deps.messages.pin(messageId, ctx.contactId, pinned = false) }
    }

    /** «Открепить все» из списка закреплённых (C-0056). */
    public fun onUnpinAll() {
        ctx.scope.launch { ctx.deps.messages.unpinAll(ctx.contactId) }
    }

    /** «Отправить снова» неотправленное сообщение. */
    public fun onRetry(row: ChatMessageRow) {
        ctx.scope.launch { ctx.deps.messages.retry(row.id, ctx.contactId) }
    }
}
