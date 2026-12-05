/*
 * ChatSheetActions.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: действия окон чата одним набором: лист «Отправить», «Переслать», удаление, жалоба, просмотр фото.
 * Зачем: окна получают один параметр вместо десяти, а превью — набор-пустышку.
 * Связи: строится из ChatViewModel; пользуются ChatSheets и ChatContent.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.runtime.Immutable
import chat.inly.messenger.features.communication.chat.ChatViewModel

/**
 * Действия окон.
 *
 * @property onSendPending «Отправить» готовое вложение: подпись и «HD».
 * @property onCancelPending лист «Отправить» закрыт.
 * @property onForward выбран контакт для пересылки.
 * @property onDismissForward лист «Переслать» закрыт.
 * @property onDeleteForMe «Удалить у меня».
 * @property onDeleteForEveryone «Удалить у всех».
 * @property onDismissDelete вопрос об удалении закрыт.
 * @property onReportReason причина жалобы выбрана: `spam` / `abuse` / `other`.
 * @property onDismissReport выбор причины жалобы закрыт.
 * @property onCloseViewer фото или видео закрыты.
 */
@Immutable
internal class ChatSheetActions(
    val onSendPending: (String, Boolean) -> Unit = { _, _ -> },
    val onCancelPending: () -> Unit = {},
    val onForward: (String) -> Unit = {},
    val onDismissForward: () -> Unit = {},
    val onDeleteForMe: () -> Unit = {},
    val onDeleteForEveryone: () -> Unit = {},
    val onDismissDelete: () -> Unit = {},
    val onReportReason: (String) -> Unit = {},
    val onDismissReport: () -> Unit = {},
    val onCloseViewer: () -> Unit = {},
) {
    /** Наборы действий. */
    companion object {
        /** Действия, привязанные к ViewModel [model]. */
        fun of(model: ChatViewModel) = ChatSheetActions(
            onSendPending = model.attachments::onSendPending,
            onCancelPending = model.attachments::onCancelPending,
            onForward = model.dialogs::onForward,
            onDismissForward = model.dialogs::onDismissForward,
            onDeleteForMe = model.dialogs::onDeleteForMe,
            onDeleteForEveryone = model.dialogs::onDeleteForEveryone,
            onDismissDelete = model.dialogs::onDismissDelete,
            onReportReason = model.menu::onReport,
            onDismissReport = model.menu::onDismissReport,
            onCloseViewer = model.attachments::onCloseViewer,
        )
    }
}
