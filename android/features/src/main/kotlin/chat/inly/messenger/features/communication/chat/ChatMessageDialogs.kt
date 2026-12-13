/*
 * ChatMessageDialogs.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: действия сообщения с окном: «Удалить» (у меня или у всех) и «Переслать» (выбор контакта; вложение
 * пересылается копией файла, стикер — ссылкой на набор, C-0072).
 * Зачем: вопросы живут в состоянии экрана (разовые события — поля, а не SharedFlow); закрытие вопроса не теряет
 * сообщение, пока кнопка не нажата (ERR-0229 iOS: вопрос обнулял кандидата раньше нажатия).
 * Связи: ChatContext, MessagesService, AttachmentFiles; пользуется ChatViewModel; аналог на iOS —
 * ContactChatViewModel+Messages (delete, forward).
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Окна сообщения.
 *
 * @property ctx основа контроллеров.
 */
public class ChatMessageDialogs internal constructor(private val ctx: ChatContext) {
    /** «Удалить»: открывается вопрос; «Удалить у всех» — только для своего отправленного. */
    public fun onAskDelete(row: ChatMessageRow) {
        ctx.update { it.copy(deleteTarget = ChatUiState.DeleteTarget(row.id, row.canDeleteForEveryone)) }
    }

    /** Вопрос «Удалить?» закрыт без ответа. */
    public fun onDismissDelete() {
        ctx.update { it.copy(deleteTarget = null) }
    }

    /** «Удалить у меня». */
    public fun onDeleteForMe() {
        // Сообщение берётся из состояния: закрытие вопроса не должно его терять.
        val target = ctx.local.deleteTarget ?: return
        ctx.update { it.copy(deleteTarget = null) }
        ctx.deps.messages.deleteForMe(target.messageId, ctx.contactId)
    }

    /** «Удалить у всех». */
    public fun onDeleteForEveryone() {
        // Сообщение берётся из состояния: закрытие вопроса не должно его терять.
        val target = ctx.local.deleteTarget ?: return
        ctx.update { it.copy(deleteTarget = null) }
        ctx.scope.launch {
            ctx.deps.messages.deleteForEveryone(target.messageId, ctx.contactId)?.let(ctx::failed)
        }
    }

    /** «Переслать»: открывается лист контактов. */
    public fun onAskForward(row: ChatMessageRow) {
        ctx.update { it.copy(forwardTarget = row.id) }
    }

    /** Лист «Переслать» закрыт без выбора. */
    public fun onDismissForward() {
        ctx.update { it.copy(forwardTarget = null) }
    }

    /** Пересылка выбранному контакту [targetId]: текст как есть, вложение — копией файла, стикер — ссылкой (C-0072). */
    public fun onForward(targetId: String) {
        // Пересылаемое сообщение.
        val message = ctx.local.forwardTarget?.let(ctx::message) ?: return
        ctx.update { it.copy(forwardTarget = null) }
        ctx.scope.launch {
            // Отказ пересылки: стикер, вложение или текст.
            // Картинка превью ссылки без файла на телефоне — пересылается текст с превью без картинки (C-0053).
            val linkImageMissing = message.attachmentIsLinkImage && message.attachment?.localFile == null
            val sticker = message.displaySticker
            val failure = when {
                // Стикер пересылается ссылкой на набор: файл не перезаливается (ADR-079 п.4).
                sticker != null -> ctx.deps.messages.sendSticker(sticker, targetId, forwarded = true)
                message.attachment != null && !linkImageMissing -> forwardAttachment(message, targetId)
                else -> forwardText(message, targetId)
            }
            failure?.let(ctx::failed)
        }
    }

    /** Пересылает текст сообщения [message] контакту [targetId]. */
    private suspend fun forwardText(message: ChatMessage, targetId: String) =
        message.displayText?.let {
            ctx.deps.messages.send(it, targetId, forwarded = true, linkPreview = message.displayLinkPreview)
        }

    /** Пересылает вложение сообщения [message]: файл копируется, подпись остаётся; нет файла — пересылать нечего. */
    private suspend fun forwardAttachment(message: ChatMessage, targetId: String) =
        copyOf(message.attachment)?.let { copy ->
            ctx.deps.messages.sendAttachment(
                copy,
                message.text.orEmpty(),
                targetId,
                forwarded = true,
                linkPreview = message.displayLinkPreview,
            )
        }

    /** Копия вложения с новым файлом в папке вложений; `null` — файла нет на телефоне. */
    private suspend fun copyOf(attachment: ChatAttachment?): ChatAttachment? {
        // Имя исходного файла вложения.
        val name = attachment?.localFile ?: return null
        // Копия файла в потоке ввода-вывода.
        val copied = withContext(ctx.env.io) { ctx.deps.messages.files.duplicate(name) }
        return copied?.let {
            attachment.copy(localFile = it, serverId = null, available = false)
        }
    }
}
