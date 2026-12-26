/*
 * DesktopApp.kt
 * Inly · Десктоп · Окно
 *
 * Что делает: собирает окно десктопа из двух панелей — слева «Чаты», справа переписка — с разделителем между ними,
 * диалогами приглашения, кода и имени контакта и окном настроек; над панелями полосы «Нет сети» и ошибки (файл
 * не отправился), поверх панелей — экран звонка, пока звонок не кончился и его не закрыли (C-0027 Ф4).
 * Зачем: одна точка, где состояние (DesktopAppState) встречается с панелями без состояния; панели переиспользует
 * тест кадров.
 * Связи: вызывает Main; панели ChatListPane и ChatPane, экран звонка CallPane, диалоги InviteDialogs, окно
 * SettingsDialog; строки — DesktopStrings.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.desktop.DesktopLink
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Как часто обновляется таймер разговора на экране звонка, мс. */
private const val CALL_TIMER_STEP_MILLIS = 1_000L

/**
 * Окно десктопа: список чатов слева, переписка справа (ADR-054). [settingsOpen] — открыто ли окно настроек
 * (его просит и кнопка в шапке списка, и меню окна «Inly»), [onSettingsOpen] — просьба открыть или закрыть его.
 */
@Composable
fun DesktopApp(
    state: DesktopAppState,
    settingsOpen: Boolean = false,
    onSettingsOpen: (Boolean) -> Unit = {},
) {
    // Палитра кита и область для сетевых вызовов из диалогов.
    val colors = InlyDesktop.colors
    val scope = rememberCoroutineScope()
    // Состояние окна: контакты, сообщения, выбранный чат, отказы.
    val rows by state.rows.collectAsState()
    val contacts by state.contacts.collectAsState()
    // Список кандидатов проверяется по текущим контактам и группам, включая изменения при открытом выборе.
    val prefs by state.chatPreferences.collectAsState()
    val groups by state.groups.collectAsState()
    val choices = remember(prefs.simpleMode, rows, contacts, groups, prefs.archivedChats) {
        if (prefs.simpleMode) simpleChoices(rows, contacts, groups, prefs.archivedChats) else emptyList()
    }
    val messages by state.messages.collectAsState()
    // Поиск по чатам и сообщениям (C-0045).
    var query by remember { mutableStateOf("") }
    val focusMessage by state.focusMessage.collectAsState()
    // Превью ссылки в поле ввода (C-0053).
    val linkPreview by state.linkPreview.collectAsState()
    val linkLoading by state.linkLoading.collectAsState()
    // Закрепы сообщений по чатам (C-0056).
    val pinnedMessages by state.pinnedMessages.collectAsState()
    val selected by state.selected.collectAsState()
    // Группа выбранного чата (C-0051): `null` — личный чат, чат не выбран или меня в группе больше нет.
    val selectedGroup by state.selectedGroup.collectAsState()
    val channelView by state.channelView.collectAsState()
    val selectedGroupCall by state.selectedGroupCall.collectAsState()
    val invite by state.invite.collectAsState()
    val codeRejected by state.codeRejected.collectAsState()
    val offline by state.offline.collectAsState()
    val notice by state.notice.collectAsState()
    // Перенос истории с телефона (C-0042): полоса над списком чатов и повтор из настроек.
    val historyTransfer by state.historyTransfer.collectAsState()
    // Звонок: пока фаза не Idle, панели закрыты экраном звонка.
    val call by state.callState.collectAsState()
    val callPeerName by state.callPeerName.collectAsState()
    // «Сейчас» для таймера разговора: обновляется раз в секунду, пока на звонок ответили.
    var nowMillis by remember { mutableStateOf(monotonicMillis()) }
    LaunchedEffect(call.answeredAtMillis, call.phase) {
        while (call.answeredAtMillis != null && call.phase.isLive) {
            nowMillis = monotonicMillis()
            delay(CALL_TIMER_STEP_MILLIS)
        }
    }
    // Диалоги и введённый код.
    var inviteOpen by remember { mutableStateOf(false) }
    var codeOpen by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    // Диалог имени сразу после ввода кода: у нового контакта имени ещё нет (C-0042).
    var nameOpen by remember { mutableStateOf(false) }
    // Строка выбранного чата: из неё имя (метка, «Контакт Inly» или название группы) и признак группы.
    val selectedRow = rows.firstOrNull { row -> row.id == selected }
    // Имя выбранного чата: название группы или имя контакта.
    val title = selectedRow?.title
    // Чат группы: строки нет (меня убрали) — признак берётся по ключу чата `g:<id>`.
    val isGroup = selectedRow?.isGroup ?: GroupChat.isGroup(selected)
    // Подпись под названием группы: «N участников», а если меня убрали — «Ты больше не участник».
    val subtitle = if (isGroup) {
        selectedGroup?.let { entry -> DesktopStrings.members(entry.group.memberCount) } ?: DesktopStrings.noLongerMember
    } else {
        null
    }
    // Фото выбираемого контакта: `null` — фото нет, аватарка в шапке показывает буквы (C-0042).
    val photos by state.photos.collectAsState()
    val photo = selected?.takeUnless { isGroup }?.let { id -> photos[id] }
    // Записанное имя выбранного контакта: `null` — имени нет, поле диалога начинается с пустого.
    val label = selected?.let { id -> state.labelOf(id) }
    // Не привязан к телефону (C-0040): только QR, остальное окно скрыто.
    val link by state.link.collectAsState()
    if (link != DesktopLink.LINKED) {
        val qr by state.linkQr.collectAsState()
        val linkOffline by state.linkOffline.collectAsState()
        // Экран QR: предупреждение о второй копии Inly (C-0062) видно и до привязки.
        Column(modifier = Modifier.fillMaxSize().background(colors.screenBackground)) {
            if (notice != null) NoticeStrip(notice.orEmpty())
            LinkScreen(qr = qr, offline = linkOffline, modifier = Modifier.weight(1f))
        }
        return
    }
    Box(modifier = Modifier.fillMaxSize().background(colors.screenBackground)) {
        // Под экраном звонка чат убран из дерева доступности (C-0062 Ф5): иначе VoiceOver и пульт computer-use
        // попадают в поле «Сообщение» вместо кнопок звонка. Сам чат остаётся в композиции — черновик не теряется.
        val covered = call.phase != CallPhase.Idle
        Column(modifier = Modifier.fillMaxSize().then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)) {
            if (offline) OfflineStrip()
            if (notice != null) NoticeStrip(notice.orEmpty())
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // Строки при поиске — совпадения по имени; найденные сообщения — по всем чатам.
                val shownRows = if (query.isBlank()) rows else rows.filter { it.title.contains(query.trim(), ignoreCase = true) }
                val titles = rows.associate { it.id to it.title }
                val found = remember(messages, query, rows) { MessageSearch.search(messages.chats, query, titles::get) }
                ChatListPane(
                    rows = shownRows,
                    simpleChoices = choices.takeIf { prefs.simpleMode },
                    favorites = prefs.favorites,
                    onFavorite = state::setFavorite,
                    query = query,
                    onQuery = { query = it },
                    found = found,
                    onOpenFound = { item -> state.selectMessage(item.contactId, item.id) },
                    selectedId = selected,
                    onSelect = state::select,
                    onInvite = {
                        inviteOpen = true
                        scope.launch { state.createInvite() }
                    },
                    onCode = {
                        code = ""
                        codeOpen = true
                    },
                    onSettings = { onSettingsOpen(true) },
                    onCallByLink = state::startLinkCall,
                    historyTransfer = historyTransfer,
                    onRetryHistory = state::requestHistory,
                )
                VerticalDivider(thickness = InlySize.hairline, color = colors.surfaceCardStroke)
                val channel = channelView.channel
                if (channel != null) {
                    ChannelPane(
                        title = channel.group.title,
                        subscriberCount = channel.group.subscriberCount,
                        posts = channelView.posts,
                        canManage = channel.group.myRole.canManage,
                        commentsEnabled = channel.group.comments,
                        waitingKey = channelView.waitingKey,
                        error = channelView.error,
                        channelId = channel.group.id,
                        loadPhoto = state::channelPhoto,
                        onSendPost = state::sendPost,
                        onSendFile = state::sendPostFile,
                        onReact = state::reactPost,
                        onDeletePost = state::deletePost,
                        onPinPost = state::pinPost,
                        onPostsShown = state::markChannelRead,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    ChatPane(
                        title = title,
                        chatId = selected,
                        simpleMode = prefs.simpleMode,
                        messages = selected?.let { id -> messages.messages(id) }.orEmpty(),
                        onSend = state::send,
                        arrivalKey = arrivalTarget(selected, contacts, selectedGroup),
                        onArrival = state::sendArrival,
                        onArrivalRetry = state::retryArrival,
                        initialDraft = selected?.let { id -> state.drafts.value[id] }.orEmpty(),
                        onDraftChange = { text ->
                            selected?.let { id -> state.setDraft(id, text) }
                            state.onComposerText(text)
                        },
                        onAttach = state::sendFile,
                        onOpenAttachment = state::openAttachment,
                        onDownload = state::download,
                        onCall = { state.startCall(video = false) },
                        onVideoCall = { state.startCall(video = true) },
                        label = label,
                        onRename = { name -> selected?.let { id -> state.setLabel(id, name) } },
                        photo = photo,
                        isGroup = isGroup,
                        subtitle = subtitle,
                        disappearing = selected?.let { id -> state.disappearTimer(id) > 0 } == true,
                        canWrite = !isGroup || selectedGroup != null,
                        groupCall = selectedGroupCall,
                        senderTitle = state::senderTitle,
                        onLeave = state::leaveGroup,
                        pinnedIds = selected?.let { id -> pinnedMessages[id] }.orEmpty(),
                        onPin = state::pin,
                        onUnpinAll = state::unpinAll,
                        onSendScheduledNow = state::sendScheduledNow,
                        onDeleteScheduled = state::deleteScheduled,
                        onPollVote = state::votePoll,
                        shoppingKey = selectedGroup?.group?.takeIf { !it.isChannel && it.chatKey == selected }?.chatKey,
                        onShopping = state::changeShopping,
                        onShoppingRetry = state::retryShopping,
                        calendar = state.calendar,
                        albums = state.albums,
                        calendarReminders = prefs.reminders,
                        onPollClose = state::closePoll,
                        focusMessageId = focusMessage,
                        onFocusHandled = { state.focusMessage.value = null },
                        mentionCandidates = state::mentionCandidates,
                        onSendMentions = { text, mentions -> state.send(text, mentions) },
                        myMemberId = selectedGroup?.group?.myMemberId,
                        members = selectedGroup?.members?.map { it.memberId }?.toSet(),
                        linkPreview = linkPreview,
                        linkLoading = linkLoading,
                        onDismissLinkPreview = state::dismissLinkPreview,
                        onOpenLink = state::openInBrowser,
                        stickers = state.stickers,
                        mapTiles = state.mapTiles,
                        onSendSticker = state::sendSticker,
                        onKeepSticker = state::keepSticker,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (call.phase != CallPhase.Idle) {
            CallPane(
                peerName = callPeerName,
                state = call,
                nowMillis = nowMillis,
                surfaces = state.videoSurfaces,
                onAnswer = state::answer,
                onHangUp = state::hangUp,
                onToggleMute = state::toggleMute,
                onToggleCamera = state::toggleCamera,
                onDismiss = state::dismissEnded,
                modifier = Modifier.fillMaxSize(),
                photo = call.peerContactId?.let { id -> photos[id] },
            )
        }
    }
    if (inviteOpen) {
        InviteDialog(url = invite, onDismiss = { inviteOpen = false })
    }
    if (codeOpen) {
        CodeDialog(
            code = code,
            error = codeRejected,
            onCodeChange = { value -> code = value },
            onSubmit = {
                scope.launch {
                    if (state.redeem(code)) {
                        codeOpen = false
                        // Новый контакт выбран, но имени у него нет — сразу спрашиваем, как записать (C-0042).
                        if (state.selected.value?.let { id -> state.labelOf(id) } == null) nameOpen = true
                    }
                }
            },
            onDismiss = { codeOpen = false },
        )
    }
    if (nameOpen) {
        NameDialog(
            title = DesktopStrings.nameTitle,
            initial = label.orEmpty(),
            onSave = { name ->
                selected?.let { id -> state.setLabel(id, name) }
                nameOpen = false
            },
            onDismiss = { nameOpen = false },
        )
    }
    if (settingsOpen) {
        SettingsDialog(state = state, onDismiss = { onSettingsOpen(false) })
    }
}

/** Полоса над панелями: нет связи с сервером. */
@Composable
private fun OfflineStrip() {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Text(
        text = DesktopStrings.offline,
        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
        color = colors.error,
        modifier = Modifier.fillMaxWidth()
            .background(colors.error.copy(alpha = InlyOpacity.bannerFill))
            .padding(horizontal = InlySpacing.l, vertical = InlySpacing.xs),
    )
}

/** Полоса над панелями: файл не прочитался или не отправился; гаснет сама. */
@Composable
private fun NoticeStrip(text: String) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Text(
        text = text,
        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
        color = colors.textPrimary,
        modifier = Modifier.fillMaxWidth()
            .background(colors.warning.copy(alpha = InlyOpacity.bannerFill))
            .padding(horizontal = InlySpacing.l, vertical = InlySpacing.xs),
    )
}
