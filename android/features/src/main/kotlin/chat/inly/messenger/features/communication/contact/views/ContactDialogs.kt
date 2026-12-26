/*
 * ContactDialogs.kt
 * Inly Android · Общение · Контакт · Вид
 *
 * Что делает: окна карточки контакта: «Как записать?» (Переименовать), «Сохранить в контакты» (новый контакт или к
 * существующему), «Заблокировать?» и «Удалить контакт?».
 * Зачем: блок и удаление спрашивают подтверждение (iOS confirmationDialog); имя остаётся только на телефоне; запись в
 * Контакты телефона (C-0018) тоже спрашивает, куда писать.
 * Связи: рисует ContactContent и ContactActions; кит — InlyInputDialog, InlyConfirmDialog, InlyCard, InlyText,
 * InlySecondaryButton, InlyQuietButton.
 */

package chat.inly.messenger.features.communication.contact.views

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.buttons.InlySecondaryButton
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.content.InlyInputDialog
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyReadingWindow
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.features.communication.contact.ContactUiState
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData

/** Открытое окно карточки по состоянию [state]; ответы уходят в лямбды. */
@Composable
internal fun ContactDialogs(
    state: ContactUiState,
    onRenameSaved: (String) -> Unit,
    onRenameDismissed: () -> Unit,
    onBlockAnswered: (Boolean) -> Unit,
    onDeleteAnswered: (Boolean) -> Unit,
) {
    state.renaming?.let { prompt ->
        InlyInputDialog(
            title = stringResource(R.string.contact_name_title),
            footnote = stringResource(R.string.contact_name_footnote),
            placeholder = stringResource(R.string.invite_name_prompt),
            initial = prompt.suggestion,
            confirmTitle = stringResource(R.string.contact_name_save),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = onRenameSaved,
            onDismiss = onRenameDismissed,
        )
    }
    if (state.confirmsBlock) {
        InlyConfirmDialog(
            title = stringResource(R.string.contact_detail_block),
            message = stringResource(R.string.contact_detail_blockConfirm),
            confirmTitle = stringResource(R.string.contact_detail_block),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = { onBlockAnswered(true) },
            onDismiss = { onBlockAnswered(false) },
            destructive = true,
        )
    }
    if (state.confirmsDelete) {
        InlyConfirmDialog(
            title = stringResource(R.string.contact_detail_delete),
            message = stringResource(R.string.contact_detail_deleteConfirmAndroid),
            confirmTitle = stringResource(R.string.common_action_delete),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = { onDeleteAnswered(true) },
            onDismiss = { onDeleteAnswered(false) },
            destructive = true,
        )
    }
}

/** Окно выбора при записи в Контакты телефона (C-0018): новым контактом — [onNew], к существующему — [onExisting]. */
@Composable
internal fun PhoneSaveDialog(
    onNew: () -> Unit,
    onExisting: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        InlyReadingWindow {
            InlyCard {
                InlyText(text = stringResource(R.string.contact_phone_save), style = InlyTheme.typography.headline)
                InlySecondaryButton(
                    title = stringResource(R.string.contact_phone_new),
                    onClick = onNew,
                    icon = InlyIcon.ADD_CONTACT,
                    fullWidth = true,
                )
                InlySecondaryButton(
                    title = stringResource(R.string.contact_phone_existing),
                    onClick = onExisting,
                    icon = InlyIcon.ADD,
                    fullWidth = true,
                )
                InlyQuietButton(
                    title = stringResource(R.string.common_action_cancel),
                    onClick = onDismiss,
                    fullWidth = true,
                    style = InlyTheme.typography.subheadline,
                )
            }
        }
    }
}

/** Превью окна выбора «новый контакт / к существующему». */
@InlyPreviews
@Composable
private fun PhoneSaveDialogPreview() {
    InlyPreviewSurface {
        PhoneSaveDialog(onNew = {}, onExisting = {}, onDismiss = {})
    }
}

@InlyPreviews
@Composable
private fun ContactDialogsPreview() {
    InlyPreviewSurface {
        ContactDialogs(
            state = CommunicationPreviewData.contact.copy(confirmsBlock = true),
            onRenameSaved = {},
            onRenameDismissed = {},
            onBlockAnswered = {},
            onDeleteAnswered = {},
        )
    }
}
