/*
 * ChatComposer.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: поле ввода и отправка: текст (с «печатает…» собеседнику), ответ с цитатой, изменение своего сообщения,
 * отмена полоски, отправка текста; слишком длинный текст не уходит.
 * Зачем: после отправки поле очищается сразу, а не после ответа сервера (ERR-0228 iOS); неотправленное остаётся в ленте
 * «Не отправлено» с повтором.
 * Связи: ChatContext, MessagesService; пользуется ChatViewModel; аналог на iOS — ContactChatViewModel+Messages (send,
 * composerChanged).
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.services.messages.MessageFailure
import kotlinx.coroutines.launch

/**
 * Поле ввода.
 *
 * @property ctx основа контроллеров.
 */
public class ChatComposer internal constructor(private val ctx: ChatContext) {
    /** Текст изменился: поле запоминает его, собеседнику уходит «печатает…». */
    public fun onTextChange(text: String) {
        ctx.update { it.copy(composerText = text) }
        if (text.isNotBlank() && ctx.local.editingId == null) ctx.deps.messages.userTyped(ctx.contactId)
    }

    /** «Отправить»: изменение, ответ или обычный текст. */
    public fun onSend() {
        // Текст без пробелов по краям и состояние ответа или изменения.
        val text = ctx.local.composerText.trim()
        val local = ctx.local
        if (text.isEmpty()) return
        if (text.length > ctx.env.maxChars()) {
            ctx.failed(MessageFailure.TOO_LONG)
            return
        }
        // Поле очищается сразу (ERR-0228 iOS); ответ и изменение сброшены.
        ctx.update { it.copy(composerText = "", replyingToId = null, editingId = null) }
        ctx.scope.launch {
            // Отказ изменения или отправки.
            val failure = when {
                local.editingId != null -> ctx.deps.messages.edit(local.editingId, ctx.contactId, text)
                else -> ctx.deps.messages.send(text, ctx.contactId, replyTo = local.replyingToId)
            }
            if (failure != null && local.editingId != null) ctx.failed(failure)
        }
    }

    /** Ответ на сообщение [row]: полоска «Ответ …» над полем. */
    public fun onReply(row: ChatMessageRow) {
        ctx.update { it.copy(replyingToId = row.id, editingId = null) }
    }

    /** Изменение своего сообщения [row]: текст идёт в поле, полоска «Изменение сообщения». */
    public fun onEdit(row: ChatMessageRow) {
        ctx.update { it.copy(editingId = row.id, replyingToId = null, composerText = row.copyText.orEmpty()) }
    }

    /** Крестик полоски: ответ или изменение отменены; текст изменения из поля убирается. */
    public fun onCancelAccessory() {
        ctx.update {
            it.copy(
                replyingToId = null,
                editingId = null,
                composerText = if (it.editingId != null) "" else it.composerText,
            )
        }
    }
}
