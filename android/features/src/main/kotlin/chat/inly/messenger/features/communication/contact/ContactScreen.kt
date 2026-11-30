/*
 * ContactScreen.kt
 * Inly Android · Общение · Контакт · Экран
 *
 * Что делает: карточка контакта: аватар, имя, статус, язык и действия — «Переименовать» («Как записать?»),
 * «Сохранить в контакты» / «Убрать из контактов телефона», «Заблокировать» / «Разблокировать», «Удалить контакт».
 * Блок и удаление спрашивают подтверждение.
 * Зачем: управление контактом (iOS 2.0, ContactDetailSheet). Каждое действие — строка формы высотой 52 dp, цель
 * касания не меньше 48 dp (ERR-0216 iOS). Кнопка «Позвонить» появится с блоком E.
 * Связи: ContactViewModel; PhoneContactActions (:app собирает, C-0018); кит — InlySheetScaffold, InlyAvatar,
 * InlyFormLinkRow, InlyDestructiveFormRow, InlyConfirmDialog, InlyInputDialog; открывает AppRoot.
 */

package chat.inly.messenger.features.communication.contact

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyStatusKind
import chat.inly.messenger.designsystem.components.text.InlyStatusText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.communication.contact.views.ContactActions
import chat.inly.messenger.features.communication.contact.views.ContactDialogs
import chat.inly.messenger.features.communication.contact.views.ContactHeader
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData

/**
 * Карточка контакта; [onClose] закрывает её (кнопка «Готово» и удаление контакта), [onCall] открывает набор,
 * [phoneContact] — строка записи в Контакты телефона (null — строки нет).
 */
@Composable
public fun ContactScreen(
    viewModel: ContactViewModel,
    onClose: () -> Unit,
    onCall: (String) -> Unit,
    phoneContact: PhoneContactActions? = null,
    modifier: Modifier = Modifier,
) {
    // Состояние карточки; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Контакт удалён: карточка закрывается.
    LaunchedEffect(state.isFinished) { if (state.isFinished) onClose() }
    ContactContent(
        state = state,
        onCall = { onCall(viewModel.contactId) },
        onRename = viewModel::onRename,
        onRenameSaved = viewModel::onRenameSaved,
        onRenameDismissed = viewModel::onRenameDismissed,
        onBlockClick = viewModel::onBlockClick,
        onBlockAnswered = viewModel::onBlockAnswered,
        onDeleteClick = viewModel::onDeleteClick,
        onDeleteAnswered = viewModel::onDeleteAnswered,
        onClose = onClose,
        phoneContact = phoneContact,
        modifier = modifier,
    )
}

/** Карточка контакта без ViewModel: состояние [state] и лямбды намерений; превьюится отдельно. */
@Composable
internal fun ContactContent(
    state: ContactUiState,
    onCall: () -> Unit,
    onRename: () -> Unit,
    onRenameSaved: (String) -> Unit,
    onRenameDismissed: () -> Unit,
    onBlockClick: () -> Unit,
    onBlockAnswered: (Boolean) -> Unit,
    onDeleteClick: () -> Unit,
    onDeleteAnswered: (Boolean) -> Unit,
    onClose: () -> Unit,
    phoneContact: PhoneContactActions? = null,
    modifier: Modifier = Modifier,
) {
    InlySheetScaffold(
        title = state.title.resolve(),
        modifier = modifier,
        closeTitle = stringResource(R.string.common_action_done),
        onClose = onClose,
    ) {
        ContactHeader(state = state)
        state.error?.let { InlyStatusText(text = it.resolve(), kind = InlyStatusKind.WARNING) }
        ContactActions(
            state = state,
            onCall = onCall,
            onRename = onRename,
            onBlockClick = onBlockClick,
            onDeleteClick = onDeleteClick,
            phoneContact = phoneContact,
        )
    }
    ContactDialogs(
        state = state,
        onRenameSaved = onRenameSaved,
        onRenameDismissed = onRenameDismissed,
        onBlockAnswered = onBlockAnswered,
        onDeleteAnswered = onDeleteAnswered,
    )
}

@InlyPreviews
@Composable
private fun ContactScreenPreview() {
    InlyTheme {
        ContactScreen(
            viewModel = viewModel { CommunicationPreviewData.contactViewModel() },
            onClose = {},
            onCall = {},
            phoneContact = PhoneContactActions(isSaved = false, onSaveNew = {}, onSaveToExisting = {}, onUnlink = {}),
        )
    }
}

@InlyPreviews
@Composable
private fun ContactContentPreview() {
    InlyTheme {
        ContactContent(
            state = CommunicationPreviewData.contact,
            onCall = {},
            onRename = {},
            onRenameSaved = {},
            onRenameDismissed = {},
            onBlockClick = {},
            onBlockAnswered = {},
            onDeleteClick = {},
            onDeleteAnswered = {},
            onClose = {},
            phoneContact = PhoneContactActions(isSaved = false, onSaveNew = {}, onSaveToExisting = {}, onUnlink = {}),
        )
    }
}

/** Превью: контакт уже записан в телефон. */
@InlyPreviews
@Composable
private fun ContactContentSavedPreview() {
    InlyTheme {
        ContactContent(
            state = CommunicationPreviewData.contact,
            onCall = {},
            onRename = {},
            onRenameSaved = {},
            onRenameDismissed = {},
            onBlockClick = {},
            onBlockAnswered = {},
            onDeleteClick = {},
            onDeleteAnswered = {},
            onClose = {},
            phoneContact = PhoneContactActions(isSaved = true, onSaveNew = {}, onSaveToExisting = {}, onUnlink = {}),
        )
    }
}
