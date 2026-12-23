/*
 * ChatsScreen.kt
 * Inly Android · Чаты · Экран
 *
 * Что делает: вкладка «Чаты»: заголовок с «+» (добавить контакт, позвонить по ссылке), поле поиска по чатам и
 * сообщениям, список контактов, блок «Сообщения» с найденным и раздел «Архив»; пока контактов нет — приглашение
 * «Говорите с кем угодно на своём языке»; при отказе загрузки — текст и «Повторить».
 * Зачем: оболочка «как в WhatsApp» (iOS 2.0, ADR-0035): «Чаты» — первая вкладка, «+» — единственный вход в контакты и
 * звонки. «Добавить контакт» и список — блок D паритета; поиск по сообщениям всех чатов — C-0045.
 * Связи: InlyScreenScaffold, InlyHeroTitle, InlyIconButton, InlyDropdownMenu, InlyCard, InlyContactRow,
 * InlySearchField (кит); ChatsViewModel; открывает AppRoot (приглашение, карточка контакта, чат на найденном
 * сообщении). Аналог на iOS — вкладка «Общение» (CommunicationScreen).
 */

package chat.inly.messenger.features.communication.chats

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyLargeButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.communication.InlySearchField
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.controls.InlyDropdownMenu
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.components.layout.InlyScreenScaffold
import chat.inly.messenger.designsystem.components.text.InlyHeroTitle
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.call.rememberMicrophoneGate
import chat.inly.messenger.features.communication.chats.views.ChatsArchiveSection
import chat.inly.messenger.features.communication.chats.views.ChatsListSection
import chat.inly.messenger.features.communication.chats.views.ChatsMessageResultsSection
import chat.inly.messenger.features.communication.chats.views.ChatsSosButton
import chat.inly.messenger.features.communication.chats.views.SimpleChats
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData
import kotlinx.collections.immutable.persistentListOf

/**
 * Вкладка «Чаты». [onAddContact] открывает «Добавить контакт», [onOpenContact] — карточку контакта, [onOpenMessage] —
 * чат на найденном сообщении, [onNewGroup] — создание группы (C-0051); пункт «Позвонить по ссылке» создаёт
 * ссылку-звонок (разрешение на микрофон просится в этот момент). [sos] — кнопка SOS близким (C-0117);
 * `null` — не выбран никто, кнопки нет.
 */
@Composable
public fun ChatsScreen(
    viewModel: ChatsViewModel,
    onAddContact: () -> Unit,
    onOpenContact: (String) -> Unit,
    onCallByLink: () -> Unit,
    onOpenMessage: (contactId: String, messageId: String) -> Unit,
    onNewGroup: () -> Unit,
    modifier: Modifier = Modifier,
    sos: ChatsSos? = null,
) {
    // Состояние вкладки; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Вкладка снова на виду: контакты обновляются (собеседник мог погасить код или сменить фото).
    LifecycleStartEffect(viewModel) {
        viewModel.onAppear()
        onStopOrDispose { viewModel.onDisappear() }
    }
    // «Все чаты» открывает привычный список, не сбрасывая выбор и переключатель режима.
    var showAll by rememberSaveable(state.simpleMode) { mutableStateOf(false) }
    BackHandler(enabled = state.simpleMode && showAll) { showAll = false }
    if (state.simpleMode && !showAll) {
        // Тот же системный запрос разрешения, что и у обычного экрана набора.
        val microphone = rememberMicrophoneGate()
        val canCall by viewModel.simple.available.collectAsStateWithLifecycle(initialValue = false)
        SimpleChats(
            canCall = canCall,
            state = state,
            onOpen = onOpenContact,
            onCall = { id -> microphone { viewModel.simple.call(id) } },
            onSelect = viewModel.simple::select,
            onShowAll = { showAll = true },
            onAdd = onAddContact,
            onRetry = viewModel::onRetry,
            modifier = modifier,
            sos = sos,
        )
        return
    }
    ChatsContent(
        state = state,
        onShowFavorites = { showAll = false },
        onAddContact = onAddContact,
        onCallByLink = onCallByLink,
        onOpenContact = onOpenContact,
        onOpenMessage = onOpenMessage,
        onNewGroup = onNewGroup,
        onSearchText = viewModel::onSearchText,
        onTogglePin = viewModel::onTogglePin,
        onRetry = viewModel::onRetry,
        modifier = modifier,
        onToggleMute = viewModel::onToggleMute,
        onToggleArchive = viewModel::onToggleArchive,
        onDelete = viewModel::onAskDelete,
        sos = sos,
    )
    state.deleteCandidate?.let { candidate ->
        InlyConfirmDialog(
            title = stringResource(R.string.chat_list_deleteTitle, candidate.title.resolve()),
            message = stringResource(R.string.chat_list_deleteMessage),
            confirmTitle = stringResource(R.string.chat_list_deleteConfirm),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = { viewModel.onDeleteAnswered(confirmed = true) },
            onDismiss = { viewModel.onDeleteAnswered(confirmed = false) },
            destructive = true,
        )
    }
}

/** Вкладка «Чаты» без ViewModel: состояние [state] и лямбды намерений; превьюится отдельно. */
@Composable
internal fun ChatsContent(
    state: ChatsUiState,
    onAddContact: () -> Unit,
    onCallByLink: () -> Unit,
    onOpenContact: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onSearchText: (String) -> Unit = {},
    onOpenMessage: (contactId: String, messageId: String) -> Unit = { _, _ -> },
    onNewGroup: () -> Unit = {},
    onToggleMute: (String) -> Unit = {},
    onToggleArchive: (String) -> Unit = {},
    onDelete: (String) -> Unit = {},
    onShowFavorites: () -> Unit = {},
    sos: ChatsSos? = null,
) {
    InlyScreenScaffold(modifier = modifier) {
        ChatsHeader(onAddContact = onAddContact, onCallByLink = onCallByLink, onNewGroup = onNewGroup)
        sos?.let { ChatsSosButton(it) }
        if (state.simpleMode) {
            InlyLargeButton(
                title = stringResource(R.string.simple_favorites),
                icon = InlyIcon.ARROW_LEFT,
                onClick = onShowFavorites,
            )
        }
        if (state.showsSearch) {
            InlySearchField(
                text = state.searchText,
                onTextChange = onSearchText,
                prompt = stringResource(R.string.chats_search_prompt),
                clearLabel = stringResource(R.string.common_action_clear),
            )
        }
        if (state.rows.isNotEmpty()) {
            ChatsListSection(
                rows = state.rows,
                onOpen = onOpenContact,
                onTogglePin = onTogglePin,
                onToggleMute = onToggleMute,
                onToggleArchive = onToggleArchive,
                onDelete = onDelete,
            )
        }
        if (state.messageResults.isNotEmpty()) {
            ChatsMessageResultsSection(results = state.messageResults, onOpen = onOpenMessage)
        }
        if (state.archived.isNotEmpty()) {
            ChatsArchiveSection(
                rows = state.archived,
                onOpen = onOpenContact,
                onToggleMute = onToggleMute,
                onToggleArchive = onToggleArchive,
                onDelete = onDelete,
            )
        }
        if (state.isEmpty) EmptyChats()
        state.failure?.let { failure ->
            InlyCard {
                Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
                    InlyHintText(text = failure.resolve())
                    InlyQuietButton(title = stringResource(R.string.communication_action_retry), onClick = onRetry)
                }
            }
        }
    }
}

/** Шапка вкладки: заголовок и «+» с меню «Добавить контакт» / «Новая группа» / «Позвонить по ссылке». */
@Composable
private fun ChatsHeader(onAddContact: () -> Unit, onCallByLink: () -> Unit, onNewGroup: () -> Unit) {
    // Меню «+» открыто.
    var menuOpen by remember { mutableStateOf(false) }
    // Подписи пунктов меню на текущем языке.
    val addContact = stringResource(R.string.communication_action_addContact)
    val newGroup = stringResource(R.string.groups_chat_new)
    val callByLink = stringResource(R.string.communication_action_callByLink)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = InlySpacing.m),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        InlyHeroTitle(title = stringResource(R.string.chat_list_title))
        Box {
            InlyIconButton(
                icon = InlyIcon.ADD,
                contentDescription = stringResource(R.string.chat_list_newChat),
                onClick = { menuOpen = true },
            )
            InlyDropdownMenu(
                expanded = menuOpen,
                onDismiss = { menuOpen = false },
                items = persistentListOf(
                    InlyMenuItem(title = addContact, onClick = onAddContact),
                    InlyMenuItem(title = newGroup, onClick = onNewGroup),
                    InlyMenuItem(title = callByLink, onClick = onCallByLink),
                ),
            )
        }
    }
}

/** Приглашение, пока контактов нет. */
@Composable
private fun EmptyChats() {
    InlyCard {
        Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
            InlyText(
                text = stringResource(R.string.communication_empty_title),
                style = InlyTheme.typography.headline,
            )
            InlyHintText(text = stringResource(R.string.communication_empty_subtitle))
        }
    }
}

@InlyPreviews
@Composable
private fun ChatsScreenPreview() {
    InlyTheme {
        ChatsScreen(
            viewModel = viewModel { CommunicationPreviewData.chatsViewModel() },
            onAddContact = {},
            onOpenContact = {},
            onCallByLink = {},
            onOpenMessage = { _, _ -> },
            onNewGroup = {},
        )
    }
}

@InlyPreviews
@Composable
private fun ChatsContentPreview() {
    InlyTheme {
        ChatsContent(
            state = CommunicationPreviewData.chats,
            onAddContact = {},
            onCallByLink = {},
            onOpenContact = {},
            onTogglePin = {},
            onRetry = {},
        )
    }
}

@InlyPreviews
@Composable
private fun ChatsEmptyPreview() {
    InlyTheme {
        ChatsContent(
            state = ChatsUiState(isLoaded = true),
            onAddContact = {},
            onCallByLink = {},
            onOpenContact = {},
            onTogglePin = {},
            onRetry = {},
        )
    }
}

@InlyPreviews
@Composable
private fun ChatsSearchPreview() {
    InlyTheme {
        ChatsContent(
            state = CommunicationPreviewData.chatsSearch,
            onAddContact = {},
            onCallByLink = {},
            onOpenContact = {},
            onTogglePin = {},
            onRetry = {},
        )
    }
}
