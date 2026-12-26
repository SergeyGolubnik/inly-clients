/*
 * ChatAttachmentDisplay.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: вложение для экрана: вид кита, состояние файла (готово, скачать, передаётся с долей, недоступно),
 * название вида («Фото», «Голосовое сообщение») для превью и цитаты.
 * Зачем: пузырь, превью в списке «Чаты» и цитата показывают вложение одинаково; тексты — из ресурсов (ADR-0009 iOS).
 * Связи: ChatAttachment (:models), ChatAttachmentUi, ChatRowBuilder, ChatsViewModel; аналог на iOS —
 * ChatAttachment+Display.swift.
 */

package chat.inly.messenger.features.communication.chat.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentKind
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentState
import chat.inly.messenger.features.communication.chat.model.ChatAttachmentUi
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.AttachmentTransfer
import chat.inly.messenger.models.messages.ChatAttachment

/** Название вида для превью и цитаты. */
internal fun AttachmentKind.title(): UiText = UiText.Res(
    when (this) {
        AttachmentKind.IMAGE -> R.string.chat_attach_kindPhoto
        AttachmentKind.VIDEO -> R.string.chat_attach_kindVideo
        AttachmentKind.FILE -> R.string.chat_attach_document
        AttachmentKind.VOICE -> R.string.chat_attach_kindVoice
    },
)

/** Название вида вложения: у видеокружка — «Видеосообщение» (C-0054), у своего стикера — «Стикер 😎» (C-0126). */
internal fun ChatAttachment.kindTitle(): UiText = when {
    videoNote -> UiText.Res(R.string.chat_videoNote_label)
    stickerEmoji != null -> UiText.Res(R.string.chat_preview_sticker, UiText.Raw(stickerEmoji.orEmpty()))
    else -> kind.title()
}

/** Состояние файла для пузыря. */
internal fun ChatAttachment.displayState(): InlyAttachmentState = when (transfer) {
    AttachmentTransfer.UPLOADING, AttachmentTransfer.DOWNLOADING -> InlyAttachmentState.Loading(progress)
    AttachmentTransfer.IDLE -> when {
        isLocal -> InlyAttachmentState.Ready
        available -> InlyAttachmentState.Download
        else -> InlyAttachmentState.Gone
    }
}

/** Вложение для строки ленты. */
internal fun ChatAttachment.toUi(): ChatAttachmentUi = ChatAttachmentUi(
    kind = when (kind) {
        AttachmentKind.IMAGE -> InlyAttachmentKind.PHOTO
        AttachmentKind.VIDEO -> InlyAttachmentKind.VIDEO
        AttachmentKind.FILE -> InlyAttachmentKind.FILE
        AttachmentKind.VOICE -> InlyAttachmentKind.VOICE
    },
    state = displayState(),
    sizeBytes = size,
    durationMs = durationMs,
    aspect = width?.let { w -> height?.let { h -> w.toFloat() / maxOf(1, h) } },
    name = name,
    localFile = localFile,
    mime = mime,
    kindTitle = kindTitle(),
    videoNote = videoNote,
    stickerEmoji = stickerEmoji,
)
