/*
 * ChatAttachments.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: вложения в чате: меню «скрепки» (фото и видео, камера, документ), подготовка выбранного файла, лист
 * «Отправить» с подписью и «HD», отправка, касание вложения (скачать, открыть фото и видео, открыть документ,
 * проиграть голосовое), скорость голосового.
 * Зачем: файл — только на телефонах собеседников (ADR-0037 iOS): готовый файл ждёт подписи в папке вложений, а при
 * отмене удаляется; во время разговора, перевода и звонка голосовые не играют (звук занят).
 * Связи: ChatContext, AttachmentPreparer, MessagesService, VoicePlayer; пользуется ChatViewModel; аналог на iOS —
 * ContactChatViewModel+Attachments.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentKind
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentState
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.features.communication.chat.model.ChatRequest
import chat.inly.messenger.features.communication.chat.presentation.noticeText
import chat.inly.messenger.features.communication.chat.presentation.title
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.services.messages.PrepareOutcome
import kotlinx.coroutines.launch

/**
 * Вложения чата.
 *
 * @property ctx основа контроллеров.
 * @property voice голосовые: касание голосового вложения играет его.
 */
@Suppress("TooManyFunctions") // по функции на каждое намерение вложений
public class ChatAttachments internal constructor(private val ctx: ChatContext, private val voice: ChatVoice) {
    /** «Фото и видео»: система показывает свой выбор, разрешений на всё хранилище не нужно. */
    public fun onChooseGallery() {
        ctx.request(ChatRequest.PickMedia)
    }

    /** «Камера»: экран сам спросит разрешение и снимет фото. */
    public fun onChooseCamera() {
        ctx.request(ChatRequest.TakePhoto)
    }

    /** «Снять видео»: экран сам спросит разрешение и запишет видео системной камерой. */
    public fun onChooseVideoCamera() {
        ctx.request(ChatRequest.TakeVideo)
    }

    /** «Документ»: системное окно выбора файла. */
    public fun onChooseDocument() {
        ctx.request(ChatRequest.PickDocument)
    }

    /** Камера не разрешена: уведомление с кнопкой настроек. */
    public fun onCameraDenied() {
        ctx.notice(UiText.Res(R.string.chat_attach_cameraDenied), opensSettings = true)
    }

    /** Выбрано фото или видео [source] (адрес `content://`); [isVideo] — видео. */
    public fun onMediaPicked(source: String, isVideo: Boolean) {
        prepare(source) {
            if (isVideo) ctx.deps.preparer.video(source, hd = false) else ctx.deps.preparer.photo(source, hd = false)
        }
    }

    /** Выбран документ [source] (адрес `content://`). */
    public fun onDocumentPicked(source: String) {
        prepare(source) { ctx.deps.preparer.document(source) }
    }

    /** «Отправить» готовое вложение с подписью [caption]; [hd] — фото крупнее (файл собирается заново). */
    public fun onSendPending(caption: String, hd: Boolean) {
        // Состояние на момент нажатия и готовое вложение.
        val local = ctx.local
        val attachment = local.pendingAttachment ?: return
        ctx.update { it.copy(pending = null, pendingAttachment = null, pendingSource = null) }
        ctx.scope.launch {
            // Фото в «HD» собирается заново из исходника; прежний файл удаляется.
            val source = local.pendingSource
            val ready = if (hd && source != null && attachment.kind in HD_KINDS) {
                // Тот же источник собирается крупнее; не вышло — уходит прежнее вложение, его файл остаётся.
                val bigger = if (attachment.kind == AttachmentKind.VIDEO) {
                    ctx.deps.preparer.video(source, hd = true)
                } else {
                    ctx.deps.preparer.photo(source, hd = true)
                }
                (bigger as? PrepareOutcome.Ready)?.attachment?.also {
                    attachment.localFile?.let(ctx.deps.messages.files::remove)
                } ?: attachment
            } else {
                attachment
            }
            ctx.deps.messages.sendAttachment(ready, caption, ctx.contactId, replyTo = local.replyingToId)
        }
        ctx.update { it.copy(replyingToId = null) }
    }

    /** Лист «Отправить» закрыт: готовый файл удаляется. */
    public fun onCancelPending() {
        ctx.local.pendingAttachment?.localFile?.let(ctx.deps.messages.files::remove)
        ctx.update { it.copy(pending = null, pendingAttachment = null, pendingSource = null) }
    }

    /** Касание вложения: скачать, открыть фото или видео на весь экран, открыть документ. */
    public fun onAttachmentClick(row: ChatMessageRow) {
        // Вложение строки.
        val attachment = row.attachment ?: return
        when {
            attachment.state == InlyAttachmentState.Download -> download(row)
            attachment.state != InlyAttachmentState.Ready -> Unit
            attachment.kind == InlyAttachmentKind.FILE ->
                attachment.localFile?.let { ctx.request(ChatRequest.OpenFile(it, attachment.mime)) }
            attachment.kind == InlyAttachmentKind.VOICE -> voice.onPlay(row)
            else -> attachment.localFile?.let { file ->
                // Видео или фото и вид просмотра.
                val video = attachment.kind == InlyAttachmentKind.VIDEO
                val kind = if (video) AttachmentKind.VIDEO else AttachmentKind.IMAGE
                ctx.update { it.copy(viewer = ChatUiState.Viewer(kind, file)) }
            }
        }
    }

    /** Фото или видео закрыты. */
    public fun onCloseViewer() {
        ctx.update { it.copy(viewer = null) }
    }

    /** Скачивание вложения [row]. */
    private fun download(row: ChatMessageRow) {
        ctx.scope.launch { ctx.deps.messages.download(row.id, ctx.contactId) }
    }

    /** Готовит выбранный файл [source] функцией [work]: готов — лист «Отправить», нет — уведомление. */
    private fun prepare(source: String, work: suspend () -> PrepareOutcome) {
        ctx.update { it.copy(isPreparing = true) }
        ctx.scope.launch {
            when (val outcome = work()) {
                is PrepareOutcome.Failed -> ctx.notice(outcome.reason.noticeText(ctx.env.maxFileBytes()))
                is PrepareOutcome.Ready -> showPending(outcome, source)
            }
            ctx.update { it.copy(isPreparing = false) }
        }
    }

    /** Показывает лист «Отправить» для готового вложения. */
    private fun showPending(ready: PrepareOutcome.Ready, source: String) {
        // Готовое вложение.
        val attachment = ready.attachment
        // Имя файла в папке вложений.
        val file = attachment.localFile ?: return
        ctx.update {
            it.copy(
                pendingAttachment = attachment,
                pendingSource = source,
                pending = ChatUiState.Pending(
                    kind = attachment.kind,
                    fileName = file,
                    title = attachment.name?.let(UiText::Raw) ?: attachment.kind.title(),
                    detailBytes = attachment.size,
                    canHd = attachment.kind in HD_KINDS,
                ),
            )
        }
    }

    /** Значения вложений. */
    private companion object {
        /** Виды вложений с переключателем «HD»: фото и видео. */
        val HD_KINDS: Set<AttachmentKind> = setOf(AttachmentKind.IMAGE, AttachmentKind.VIDEO)
    }
}
