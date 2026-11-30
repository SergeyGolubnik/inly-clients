/*
 * ContactActions.kt
 * Inly Android · Общение · Контакт · Вид
 *
 * Что делает: действия карточки контакта — «Позвонить», «Переименовать», «Сохранить в контакты» / «Убрать из
 * контактов телефона», «Заблокировать» / «Разблокировать», «Удалить контакт»: строки формы высотой 52 dp, цель
 * касания не меньше 48 dp.
 * Зачем: ERR-0216 iOS — на iOS строки действий были мельче нормы; здесь все действия — кит-строки формы. У контакта,
 * удалившего данные, блок и переименование недоступны. Запись в Контакты телефона (C-0018) показывает одно из двух
 * состояний, а выбор «новый / к существующему» спрашивает окно ContactDialogs.
 * Связи: рисует ContactContent; PhoneContactActions (намерения :app); кит — InlyFormLinkRow, InlyDestructiveFormRow.
 */

package chat.inly.messenger.features.communication.contact.views

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.controls.InlyDestructiveFormRow
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.features.communication.contact.ContactUiState
import chat.inly.messenger.features.communication.contact.PhoneContactActions
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData

/** Действия карточки по состоянию [state]; [phoneContact] — запись в Контакты телефона, null — строки нет. */
@Composable
internal fun ContactActions(
    state: ContactUiState,
    onCall: () -> Unit,
    onRename: () -> Unit,
    onBlockClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
    phoneContact: PhoneContactActions? = null,
) {
    if (state.canCall) {
        InlyFormLinkRow(
            title = stringResource(R.string.contact_detail_call),
            icon = InlyIcon.CALL,
            onClick = onCall,
            modifier = modifier,
        )
    }
    if (!state.isDeleted) {
        // Связанный с книгой контакт показывается под именем из книги — переименовывают там (C-0018, ADR-043).
        if (phoneContact?.isSaved != true) {
            InlyFormLinkRow(
                title = stringResource(R.string.contact_detail_rename),
                icon = InlyIcon.RENAME,
                onClick = onRename,
                modifier = modifier,
            )
        }
        if (phoneContact != null) {
            // Окно выбора «новый контакт / к существующему»: состояние живёт во вью, модель его не знает (ERR-0022).
            var showsSaveChoice by remember { mutableStateOf(false) }
            InlyFormLinkRow(
                title = stringResource(
                    if (phoneContact.isSaved) R.string.contact_phone_unlink else R.string.contact_phone_save,
                ),
                icon = if (phoneContact.isSaved) InlyIcon.REMOVE_ITEM else InlyIcon.ADD_CONTACT,
                onClick = { if (phoneContact.isSaved) phoneContact.onUnlink() else showsSaveChoice = true },
                modifier = modifier,
            )
            if (showsSaveChoice) {
                PhoneSaveDialog(
                    onNew = {
                        showsSaveChoice = false
                        phoneContact.onSaveNew()
                    },
                    onExisting = {
                        showsSaveChoice = false
                        phoneContact.onSaveToExisting()
                    },
                    onDismiss = { showsSaveChoice = false },
                )
            }
        }
        InlyFormLinkRow(
            title = stringResource(
                if (state.isBlocked) R.string.contact_detail_unblock else R.string.contact_detail_block,
            ),
            icon = InlyIcon.BLOCK,
            onClick = onBlockClick,
            modifier = modifier,
        )
    }
    InlyDestructiveFormRow(
        title = stringResource(R.string.contact_detail_delete),
        icon = InlyIcon.DELETE,
        onClick = onDeleteClick,
        modifier = modifier,
    )
}

/** Превью: контакт ещё не записан в телефон. */
@InlyPreviews
@Composable
private fun ContactActionsPreview() {
    InlyPreviewSurface {
        ContactActions(
            state = CommunicationPreviewData.contact,
            onCall = {},
            onRename = {},
            onBlockClick = {},
            onDeleteClick = {},
            phoneContact = PhoneContactActions(isSaved = false, onSaveNew = {}, onSaveToExisting = {}, onUnlink = {}),
        )
    }
}

/** Превью: контакт уже записан в телефон — строка «Убрать из контактов телефона». */
@InlyPreviews
@Composable
private fun ContactActionsSavedPreview() {
    InlyPreviewSurface {
        ContactActions(
            state = CommunicationPreviewData.contact,
            onCall = {},
            onRename = {},
            onBlockClick = {},
            onDeleteClick = {},
            phoneContact = PhoneContactActions(isSaved = true, onSaveNew = {}, onSaveToExisting = {}, onUnlink = {}),
        )
    }
}
