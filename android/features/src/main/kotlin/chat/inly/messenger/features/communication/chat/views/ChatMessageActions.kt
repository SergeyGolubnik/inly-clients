/*
 * ChatMessageActions.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: собирает действия над сообщением в один набор лямбд: ответить, изменить, скопировать, переслать, удалить,
 * закрепить, повторить, пожаловаться, реакция, вложение, голосовое, цитата.
 * Зачем: пузырь и меню получают один параметр вместо пятнадцати, а превью — набор-пустышку.
 * Связи: строится из ChatViewModel; пользуются ChatBubbleItem и ChatTimeline.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.runtime.Immutable
import chat.inly.messenger.features.communication.chat.ChatViewModel
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow

/**
 * Действия над сообщением.
 *
 * @property onReply «Ответить».
 * @property onEdit «Изменить».
 * @property onCopy «Копировать».
 * @property onForward «Переслать».
 * @property onDelete «Удалить».
 * @property onTogglePin закрепить или открепить.
 * @property onRetry «Отправить ещё раз».
 * @property onReact реакция [String] на сообщение.
 * @property onAttachment касание вложения.
 * @property onQuote касание цитаты: к исходному сообщению.
 * @property onVoiceSpeed следующая скорость голосового.
 * @property onShare «Поделиться» ответом Inly.
 * @property onReadAloud «Прочитать вслух» ответ Inly.
 * @property onReport «Пожаловаться» на чужое сообщение группы.
 * @property onKeepSticker «Добавить в мои стикеры» (C-0126).
 */
@Immutable
internal class ChatMessageActions(
    val onReply: (ChatMessageRow) -> Unit = {},
    val onEdit: (ChatMessageRow) -> Unit = {},
    val onCopy: (ChatMessageRow) -> Unit = {},
    val onForward: (ChatMessageRow) -> Unit = {},
    val onDelete: (ChatMessageRow) -> Unit = {},
    val onTogglePin: (ChatMessageRow) -> Unit = {},
    val onRetry: (ChatMessageRow) -> Unit = {},
    val onReact: (ChatMessageRow, String) -> Unit = { _, _ -> },
    val onAttachment: (ChatMessageRow) -> Unit = {},
    val onQuote: (ChatMessageRow) -> Unit = {},
    val onVoiceSpeed: () -> Unit = {},
    val onShare: (ChatMessageRow) -> Unit = {},
    val onReadAloud: (ChatMessageRow) -> Unit = {},
    val onReport: (ChatMessageRow) -> Unit = {},
    val onKeepSticker: (ChatMessageRow) -> Unit = {},
) {
    /** Наборы действий. */
    companion object {
        /** Действия, привязанные к ViewModel [model]. */
        fun of(model: ChatViewModel): ChatMessageActions = ChatMessageActions(
            onReply = model.composer::onReply,
            onEdit = model.composer::onEdit,
            onCopy = model.menu::onCopy,
            onForward = model.dialogs::onAskForward,
            onDelete = model.dialogs::onAskDelete,
            onTogglePin = model.menu::onTogglePin,
            onRetry = model.menu::onRetry,
            onReact = model.menu::onReact,
            onAttachment = model.attachments::onAttachmentClick,
            onQuote = { row -> row.replyToId?.let(model.search::onShowMessage) },
            onVoiceSpeed = model.voice::onSpeed,
            onReport = model.menu::onAskReport,
            onKeepSticker = model.stickers::onKeep,
        )
    }
}
