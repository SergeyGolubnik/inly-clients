/*
 * InlyKitGalleryChat.kt
 * Inly Android · Кит «Sova» · Каталог (отладка)
 *
 * Что делает: образцы компонентов чата для каталога кита: пузыри (текст, перевод, ответ, вложения, ошибка),
 * разделители, плашка закрепа, событие звонка, счётчик непрочитанных, композер, поле поиска.
 * Зачем: «новые элементы — сначала в кит с превью» (блок H паритета): каталог на эмуляторе показывает вложенную
 * прокрутку и тёмную тему, которых превью не ловят (GOTCHAS).
 * Связи: InlyKitGallery (раздел «Chat»); компоненты — designsystem/components/communication.
 */

package chat.inly.messenger.designsystem.gallery

import androidx.compose.runtime.Composable
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentKind
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentModel
import chat.inly.messenger.designsystem.components.communication.InlyChatConfirmBar
import chat.inly.messenger.designsystem.components.communication.InlyChatStopBar
import chat.inly.messenger.designsystem.components.communication.InlyComposer
import chat.inly.messenger.designsystem.components.communication.InlyDaySeparator
import chat.inly.messenger.designsystem.components.communication.InlyEventBubble
import chat.inly.messenger.designsystem.components.communication.InlyMessageBubble
import chat.inly.messenger.designsystem.components.communication.InlyMessageStatus
import chat.inly.messenger.designsystem.components.communication.InlyPinnedMessageBar
import chat.inly.messenger.designsystem.components.communication.InlySearchField
import chat.inly.messenger.designsystem.components.communication.InlyUnreadBadge
import chat.inly.messenger.designsystem.components.communication.InlyVoiceControl
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon

/** Образцы компонентов чата. */
@Composable
internal fun ChatSamples() {
    InlyDaySeparator(title = "Today")
    InlyMessageBubble(
        text = "**Sunny**, 21 °C\n- wind *light*\n\nSources:\n• [ARSO](https://meteo.arso.gov.si/)",
        meta = "21:38",
        markdown = true,
    )
    InlyChatStopBar(status = "searching the web…", stopTitle = "Stop", onStop = {})
    InlyChatConfirmBar(
        subject = "Anna Novak",
        confirmTitle = "Call",
        cancelTitle = "Cancel",
        icon = InlyIcon.CALL,
        onConfirm = {},
        onCancel = {},
    )
    InlyPinnedMessageBar("Pinned message", "Meet at the station at 8", "Unpin", onClick = {}, onUnpin = {})
    InlyMessageBubble(text = "Hola, ¿qué tal?", secondaryText = "Hi, how are you?", meta = "21:40")
    InlyMessageBubble(
        text = "All good, thanks!",
        meta = "21:41",
        isMine = true,
        status = InlyMessageStatus.READ,
        quoteTitle = "Anna",
        quoteText = "Hola, ¿qué tal?",
        reaction = "👍",
    )
    InlyDaySeparator(title = "New messages", highlighted = true)
    InlyMessageBubble(
        text = "Look at this",
        meta = "21:45",
        isMine = true,
        status = InlyMessageStatus.DELIVERED,
        attachment = InlyAttachmentModel(InlyAttachmentKind.PHOTO, detail = "1,2 MB", aspect = 1.3f),
    )
    InlyMessageBubble(
        text = "",
        meta = "21:46",
        attachment = InlyAttachmentModel(InlyAttachmentKind.VOICE, detail = "0:07", progress = 0.4f, speedTitle = "1×"),
    )
    InlyMessageBubble(
        text = "See you",
        meta = "21:47",
        isMine = true,
        status = InlyMessageStatus.FAILED,
        footnote = "Not sent — tap to retry",
        footnoteIsError = true,
    )
    InlyEventBubble(InlyIcon.CALL, "Outgoing call", "Yesterday, 21:40 · 3:05", badge = "Translated", isMine = true)
    InlyUnreadBadge(count = 12)
    InlySearchField(text = "station", onTextChange = {}, prompt = "Search", clearLabel = "Clear")
    // Команды голосового образца.
    val voice = InlyVoiceControl("Record", "Slide to cancel", "Lock", "Delete", "Send", {}, {}, {}, {})
    InlyComposer("", {}, "Message", "Send", canSend = false, onSend = {}, voice = voice)
    InlyComposer("Hi there", {}, "Message", "Send", canSend = true, onSend = {})
}

@InlyPreviews
@Composable
private fun ChatSamplesPreview() {
    InlyPreviewSurface { ChatSamples() }
}
