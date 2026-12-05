/*
 * ChatMessageMenu.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: действия меню сообщения, которым не нужно окно: реакция, копировать, закрепить и открепить, повторить
 * отправку, пожаловаться на чужое сообщение группы.
 * Зачем: меню по долгому касанию «как в WhatsApp»; одно место для действий без окна.
 * Связи: ChatContext, MessagesService; пользуется ChatViewModel; аналог на iOS — ContactChatViewModel+Messages.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.features.communication.chat.model.ChatRequest
import chat.inly.messenger.features.communication.groups.text
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.groups.GroupResult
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

    /** «Пожаловаться»: открывается выбор причины — спам, оскорбление, другое. */
    public fun onAskReport(row: ChatMessageRow) {
        ctx.update { it.copy(reportTarget = ChatUiState.ReportTarget(row.id)) }
    }

    /** Выбор причины жалобы закрыт без ответа. */
    public fun onDismissReport() {
        ctx.update { it.copy(reportTarget = null) }
    }

    /** Жалоба с причиной [reason] (`spam` / `abuse` / `other`): копию содержимого видят владелец и админы группы. */
    public fun onReport(reason: String) {
        // Сообщение берётся из состояния: закрытие листа не должно его терять.
        val target = ctx.local.reportTarget ?: return
        // Группа и её каталог: жаловаться можно только в группе.
        val groups = ctx.deps.groups ?: return
        val groupId = GroupChat.groupId(ctx.contactId) ?: return
        ctx.update { it.copy(reportTarget = null) }
        ctx.scope.launch {
            // Копия текста: владельцу и админам уходит то, на что жалуются.
            val copy = ctx.message(target.messageId)?.displayText
            val notice = when (val result = groups.report(groupId, target.messageId, copy, reason)) {
                is GroupResult.Done -> UiText.Res(R.string.groups_report_sent)
                is GroupResult.Failed -> result.failure.text()
            }
            ctx.notice(notice)
        }
    }
}
