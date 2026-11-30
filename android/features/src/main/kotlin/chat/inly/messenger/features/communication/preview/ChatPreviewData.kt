/*
 * ChatPreviewData.kt
 * Inly Android · Features · Общение · Превью
 *
 * Что делает: готовые строки и состояние чата для превью: чужое и своё сообщение, фото, голосовое, документ, цитата,
 * «не отправлено», закреп и разделитель дня.
 * Зачем: каждый вид чата показывается в превью без сервисов и без сети.
 * Связи: пользуются превью views чата и ChatScreen; в боевом коде не используется (правило R6).
 */

package chat.inly.messenger.features.communication.preview

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentKind
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentState
import chat.inly.messenger.designsystem.components.communication.InlyMessageStatus
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.features.communication.chat.model.ChatAttachmentUi
import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import kotlinx.collections.immutable.persistentListOf

/** Данные превью чата. */
internal object ChatPreviewData {
    /** Чужое сообщение. */
    val incomingRow: ChatMessageRow = row("m1", isMine = false, text = R.string.demo_chat_peerLine1)

    /** Своё сообщение, доставленное. */
    val outgoingRow: ChatMessageRow = row("m2", isMine = true, text = R.string.demo_chat_myLine1)
        .copy(status = InlyMessageStatus.DELIVERED)

    /** Своё сообщение, которое не ушло. */
    val failedRow: ChatMessageRow = row("m3", isMine = true, text = R.string.demo_chat_peerLine2)
        .copy(
            status = InlyMessageStatus.FAILED,
            footnote = UiText.Res(R.string.chat_failure_retry),
            footnoteIsError = true,
            canRetry = true,
        )

    /** Голосовое сообщение. */
    val voiceRow: ChatMessageRow = row("m4", isMine = false, text = R.string.chat_attach_kindVoice)
        .copy(attachment = attachment(InlyAttachmentKind.VOICE, durationMs = 7_000))

    /** Документ. */
    val documentRow: ChatMessageRow = row("m5", isMine = true, text = R.string.chat_attach_document)
        .copy(attachment = attachment(InlyAttachmentKind.FILE, sizeBytes = 240_000))

    /** Фото, ещё не скачанное. */
    val downloadRow: ChatMessageRow = row("m6", isMine = false, text = R.string.chat_attach_kindPhoto)
        .copy(attachment = attachment(InlyAttachmentKind.PHOTO, state = InlyAttachmentState.Download))

    /** Состояние чата с несколькими сообщениями. */
    val state: ChatUiState = ChatUiState(
        entries = persistentListOf(
            ChatEntry.Day("d1", UiText.Res(R.string.chat_day_today)),
            ChatEntry.Message(incomingRow),
            ChatEntry.Message(outgoingRow),
            ChatEntry.Message(voiceRow),
            ChatEntry.Message(documentRow),
            ChatEntry.Message(failedRow),
        ),
        canWrite = true,
        canCall = true,
        composer = ChatUiState.Composer(canAttach = true, voice = ChatUiState.Voice()),
        pinned = persistentListOf(
            ChatUiState.Pinned("m1", UiText.Res(R.string.demo_chat_peerLine1)),
            ChatUiState.Pinned("m2", UiText.Res(R.string.demo_chat_peerLine1)),
        ),
    )

    /** Строка с текстом из ресурса [text]. */
    private fun row(id: String, isMine: Boolean, text: Int): ChatMessageRow = ChatMessageRow(
        id = id,
        isMine = isMine,
        text = UiText.Res(text),
        meta = UiText.Res(R.string.chat_status_sent),
        status = InlyMessageStatus.NONE,
        statusLabel = null,
        header = null,
        quoteTitle = null,
        quoteText = null,
        replyToId = null,
        reaction = null,
        footnote = null,
        footnoteIsError = false,
        isDeleted = false,
        copyText = null,
        attachment = null,
        canReply = true,
        canEdit = false,
        canDeleteForEveryone = false,
        canRetry = false,
        canReact = true,
    )

    /** Вложение вида [kind] для превью. */
    private fun attachment(
        kind: InlyAttachmentKind,
        state: InlyAttachmentState = InlyAttachmentState.Ready,
        sizeBytes: Long = 0,
        durationMs: Int? = null,
    ): ChatAttachmentUi = ChatAttachmentUi(
        kind = kind,
        state = state,
        sizeBytes = sizeBytes,
        durationMs = durationMs,
        aspect = 1.33f,
        name = "report.pdf".takeIf { kind == InlyAttachmentKind.FILE },
        localFile = null,
        mime = "application/octet-stream",
        kindTitle = UiText.Res(R.string.chat_attach_document),
    )
}
