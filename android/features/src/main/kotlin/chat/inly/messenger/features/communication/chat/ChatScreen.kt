/*
 * ChatScreen.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: экран чата с контактом (и чат группы): шапка с кнопками звонка (у группы — голосом и видео, C-0071),
 * плашка «Идёт звонок» с «Войти», закреп, лента сообщений, поле ввода; окна «Отправить», «Переслать», удаление, жалоба,
 * выбор таймера исчезающих (C-0068), выбор времени отправки и список отложенных (C-0069), опросы (C-0070), лист
 * стикеров (C-0072) и просмотр фото.
 * Зачем: переписка с собеседником на языках без языкового барьера; сообщения хранятся только на телефоне.
 * Связи: ChatViewModel, пакет views; кит — Sova*; открывается по AppRoute.Chat из «Чатов», пуша и карточки контакта.
 * Аналог на iOS — ContactChatView.
 */

package chat.inly.messenger.features.communication.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.designsystem.components.layout.inlyChatBackdrop
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.communication.chat.views.ChatAlbumsHost
import chat.inly.messenger.features.communication.chat.views.ChatCalendarSheet
import chat.inly.messenger.features.communication.chat.views.ChatComposerActions
import chat.inly.messenger.features.communication.chat.views.ChatComposerView
import chat.inly.messenger.features.communication.chat.views.ChatDeleteSheet
import chat.inly.messenger.features.communication.chat.views.ChatDisappearSheet
import chat.inly.messenger.features.communication.chat.views.ChatForwardSheet
import chat.inly.messenger.features.communication.chat.views.ChatGeoHost
import chat.inly.messenger.features.communication.chat.views.ChatHeaderActions
import chat.inly.messenger.features.communication.chat.views.ChatHeaderView
import chat.inly.messenger.features.communication.chat.views.ChatLiveBanner
import chat.inly.messenger.features.communication.chat.views.ChatMessageActions
import chat.inly.messenger.features.communication.chat.views.ChatPollCloseSheet
import chat.inly.messenger.features.communication.chat.views.ChatPollSheet
import chat.inly.messenger.features.communication.chat.views.ChatPollVotersSheet
import chat.inly.messenger.features.communication.chat.views.ChatReportSheet
import chat.inly.messenger.features.communication.chat.views.ChatRequestEffect
import chat.inly.messenger.features.communication.chat.views.ChatRequestResults
import chat.inly.messenger.features.communication.chat.views.ChatScheduleSheet
import chat.inly.messenger.features.communication.chat.views.ChatScheduledSheet
import chat.inly.messenger.features.communication.chat.views.ChatSendSheet
import chat.inly.messenger.features.communication.chat.views.ChatSheetActions
import chat.inly.messenger.features.communication.chat.views.ChatShoppingSheet
import chat.inly.messenger.features.communication.chat.views.ChatStickerSheet
import chat.inly.messenger.features.communication.chat.views.ChatTimeline
import chat.inly.messenger.features.communication.chat.views.ChatViewerHost
import chat.inly.messenger.features.communication.chat.views.openAppSettings
import chat.inly.messenger.features.communication.preview.ChatPreviewData
import chat.inly.messenger.features.communication.preview.ChatPreviewServices
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.maps.MapTiles
import chat.inly.messenger.services.stickers.StickerStore

/**
 * Чат с контактом.
 *
 * @param viewModel состояние и намерения чата.
 * @param onBack закрыть чат.
 * @param onOpenContact открыть карточку контакта.
 * @param onCall открыть набор звонка контакту.
 * @param onGroupCall открыть звонок группы: id группы и `true` — видео (C-0071).
 * @param onJoinGroupCall войти в идущий звонок группы по id звонка из плашки (C-0071).
 * @param shared содержимое, присланное другим приложением («Поделиться»): подставляется один раз.
 * @param scrollToMessageId сообщение из поиска по всем чатам (C-0045): лента прокручивается к нему один раз.
 */
@Composable
public fun ChatScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit,
    onOpenContact: (String) -> Unit,
    onCall: (String) -> Unit,
    modifier: Modifier = Modifier,
    shared: ChatShare = ChatShare(),
    scrollToMessageId: String? = null,
    onGroupCall: (groupId: String, video: Boolean) -> Unit = { _, _ -> },
    onJoinGroupCall: (callId: String) -> Unit = {},
) {
    // Состояние чата; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Экран на виду: чат открыт для приёма, ушёл — закрыт, черновик сохранён.
    LifecycleStartEffect(viewModel) {
        viewModel.onAppear()
        onStopOrDispose { viewModel.onDisappear() }
    }
    // Присланное другим приложением подставляется один раз, а не при каждом повороте экрана.
    var sharedApplied by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(shared) {
        if (!sharedApplied && !shared.isEmpty) viewModel.onShared(shared)
        sharedApplied = true
    }
    // Найденное сообщение показывается один раз; ждём, пока лента соберётся (C-0045).
    var messageApplied by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(scrollToMessageId, state.entries.isEmpty()) {
        if (!messageApplied && scrollToMessageId != null && state.entries.isNotEmpty()) {
            viewModel.search.onShowMessage(scrollToMessageId)
            messageApplied = true
        }
    }
    // Контакта нет (удалён): чат закрывается.
    LaunchedEffect(state.isFound) { if (!state.isFound) onBack() }
    // «Назад» при открытом поиске закрывает поиск, а не чат.
    BackHandler(enabled = state.isSearching) { viewModel.search.onClose() }
    // Действия экрана: собираются один раз на ViewModel.
    val header = remember(viewModel) {
        // id группы чата: по нему открывается звонок группы (C-0071).
        val groupId = GroupChat.groupId(viewModel.contactId)
        ChatHeaderActions.of(
            viewModel,
            onBack,
            { onOpenContact(viewModel.contactId) },
            { onCall(viewModel.contactId) },
            { video -> groupId?.let { onGroupCall(it, video) } },
            onJoinGroupCall,
        )
    }
    val composer = remember(viewModel) {
        ChatComposerActions.of(viewModel, onOpenSettings = { openAppSettings(context) })
    }
    ChatContent(
        state = state,
        header = header,
        messages = remember(viewModel) { ChatMessageActions.of(viewModel) },
        composer = composer,
        sheets = remember(viewModel) { ChatSheetActions.of(viewModel) },
        results = remember(viewModel) { ChatRequestResults.of(viewModel) },
        polls = remember(viewModel) { viewModel.polls.intents() },
        stickers = remember(viewModel) { viewModel.stickers.intents() },
        stickerStore = viewModel.stickerStore,
        geo = remember(viewModel) { viewModel.geo.intents() },
        mapTiles = viewModel.mapTiles,
        onScrollHandled = viewModel.search::onScrollHandled,
        modifier = modifier,
    )
    ShoppingSheetHost(viewModel, state)
    CalendarSheetHost(viewModel, state)
    ChatAlbumsHost(viewModel, state)
}

/** Незаконченная форма события тоже принадлежит выбранному чату. */
@Composable
private fun CalendarSheetHost(viewModel: ChatViewModel, state: ChatUiState) {
    state.calendar?.let { calendar ->
        key(viewModel.contactId) {
            ChatCalendarSheet(
                state = calendar,
                hasTimer = state.disappearTimer > 0,
                onSave = viewModel.calendar::save,
                onRemove = viewModel.calendar::remove,
                onShare = viewModel.calendar::share,
                onRetry = viewModel.calendar::retry,
                onDismiss = viewModel.calendar::dismiss,
            )
        }
    }
}

/** Привязываем редактирование к выбранному чату, даже при переходе из уведомления. */
@Composable
private fun ShoppingSheetHost(viewModel: ChatViewModel, state: ChatUiState) {
    state.shopping?.let { list ->
        key(viewModel.contactId) {
            ChatShoppingSheet(
                list = list,
                hasTimer = state.disappearTimer > 0,
                onChange = viewModel.shopping::change,
                onRetry = viewModel.shopping::retry,
                onDismiss = viewModel.shopping::dismiss,
            )
        }
    }
}

/**
 * Чат без ViewModel: состояние [state] и наборы действий; превьюится отдельно.
 *
 * @param stickerStore хранилище картинок стикеров (C-0072); `null` — виден только эмодзи.
 * @param mapTiles плитки карты (C-0118).
 */
@Composable
internal fun ChatContent(
    state: ChatUiState,
    header: ChatHeaderActions,
    messages: ChatMessageActions,
    composer: ChatComposerActions,
    sheets: ChatSheetActions,
    results: ChatRequestResults,
    onScrollHandled: () -> Unit,
    modifier: Modifier = Modifier,
    polls: ChatPolls.Intents = ChatPolls.Intents(),
    stickers: ChatStickers.Intents = ChatStickers.Intents(),
    stickerStore: StickerStore? = null,
    geo: ChatGeo.Intents = ChatGeo.Intents(),
    mapTiles: MapTiles? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .inlyChatBackdrop()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        ChatHeaderView(state = state, actions = header)
        state.geo.running?.let { ChatLiveBanner(until = it.until, onStop = geo.stop) }
        ChatTimeline(
            state = state,
            actions = messages,
            fileOf = results.fileOf,
            onScrollHandled = onScrollHandled,
            modifier = Modifier.weight(1f),
            polls = polls,
            stickerStore = stickerStore,
            geo = geo,
        )
        // Композера нет: меня удалили из группы, история только для чтения.
        if (!state.hidesComposer) {
            ChatComposerView(
                state = state,
                actions = composer,
                polls = polls,
                stickers = stickers,
                onLocation = geo.open,
            )
        }
    }
    ChatOverlays(
        state = state,
        sheets = sheets,
        results = results,
        header = header,
        composer = composer,
        polls = polls,
        stickers = stickers,
        stickerStore = stickerStore,
    )
    ChatGeoHost(state = state, geo = geo, tiles = mapTiles, onOpenSettings = composer.onOpenSettings)
}

/** Окна поверх чата: листы, просмотр и обработка просьб к системе. */
@Composable
private fun ChatOverlays(
    state: ChatUiState,
    sheets: ChatSheetActions,
    results: ChatRequestResults,
    header: ChatHeaderActions,
    composer: ChatComposerActions,
    polls: ChatPolls.Intents,
    stickers: ChatStickers.Intents,
    stickerStore: StickerStore?,
) {
    state.pending?.let { ChatSendSheet(pending = it, actions = sheets) }
    state.forward?.let { ChatForwardSheet(forward = it, actions = sheets) }
    state.deleteTarget?.let { ChatDeleteSheet(target = it, actions = sheets) }
    if (state.reportTarget != null) ChatReportSheet(actions = sheets)
    if (state.disappearSheet) {
        ChatDisappearSheet(
            current = state.disappearTimer,
            onPick = header.onDisappearPick,
            onDismiss = header.onDisappearDismiss,
        )
    }
    // Отложенные: список и лист выбора времени (C-0069).
    if (state.scheduledList) {
        ChatScheduledSheet(items = state.scheduled, actions = composer, onDismiss = composer.onScheduledDismiss)
    }
    if (state.scheduleSheet) {
        ChatScheduleSheet(onPick = composer.onSchedulePick, onDismiss = composer.onScheduleDismiss)
    }
    // Опросы (C-0070): лист создания, список проголосовавших и подтверждение закрытия.
    if (state.pollSheet) ChatPollSheet(onSend = polls.send, onDismiss = polls.dismissSheet)
    state.pollVoters?.let { voters -> ChatPollVotersSheet(voters = voters, onDismiss = polls.dismissVoters) }
    if (state.pollCloseConfirm != null) {
        ChatPollCloseSheet(onConfirm = polls.confirmClose, onDismiss = polls.dismissClose)
    }
    // Стикеры (C-0072): лист выбора — вкладки наборов и сетка стикеров.
    if (state.stickers.sheet) {
        ChatStickerSheet(
            packs = state.stickers.packs,
            recent = state.stickers.recent,
            store = stickerStore,
            onSend = stickers.send,
            onDismiss = stickers.dismiss,
        )
    }
    state.viewer?.let { ChatViewerHost(viewer = it, fileOf = results.fileOf, onClose = sheets.onCloseViewer) }
    ChatRequestEffect(request = state.request, results = results)
}

@InlyPreviews
@Composable
private fun ChatScreenPreview() {
    InlyTheme {
        ChatScreen(
            viewModel = viewModel { ChatPreviewServices.chatViewModel() },
            onBack = {},
            onOpenContact = {},
            onCall = {},
        )
    }
}

@InlyPreviews
@Composable
private fun ChatContentPreview() {
    InlyTheme {
        ChatContent(
            state = ChatPreviewData.state,
            header = ChatHeaderActions(),
            messages = ChatMessageActions(),
            composer = ChatComposerActions(),
            sheets = ChatSheetActions(),
            results = ChatRequestResults(),
            onScrollHandled = {},
        )
    }
}
