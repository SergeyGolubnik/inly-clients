/*
 * ChatPane.kt
 * Inly · Десктоп · Чаты · Справа
 *
 * Что делает: правая панель окна десктопа — переписка выбранного контакта или группы: заголовок с именем и кнопками
 * с аватаркой и кнопками «Позвонить»/«Видео», лента пузырей (свои справа цветом акцента, чужие слева карточкой), автопрокрутка
 * к последнему, поле ввода снизу (Enter — отправить, Shift+Enter — перевод строки) и кнопка «Прикрепить».
 * В группе (C-0051) — «N участников» под названием, имя отправителя над пузырём, сводка реакций участников,
 * «Выйти из группы» с подтверждением; звонков и переименования нет, вышедшему поле ввода заменено подписью.
 * Вложения: превью фото 240 dp, строка «📎 имя · размер», «Скачать» для файла с сервера, полоска передачи;
 * файлы можно перетащить на ленту. Правый щелчок по пузырю — «Закрепить»/«Открепить»; под шапкой — плашка
 * закреплённых (PinnedBar, C-0056): щелчок прокручивает ленту к сообщению. Свои отложенные (C-0069) в ленте не стоят:
 * над полем ввода — плашка «Запланировано: N» (ScheduledBar) с «Отправить сейчас» и «Удалить».
 * Зачем: раскладка «список слева, переписка справа» (ADR-054); колонка ленты не шире readableWidth и по центру
 * (ADR-049), поэтому на большом окне строки не растягиваются.
 * Связи: панель без состояния — сообщения, данные и колбэки приходят снаружи (DesktopApp); образец вёрстки —
 * Android ChatScreen, ChatComposer и кит InlyMessageBubble.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyPattern
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.albums.GroupAlbums
import chat.inly.messenger.models.albums.canJoinAlbum
import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.calendar.GroupCalendar
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.AttachmentTransfer
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.models.messages.SosKind
import chat.inly.messenger.models.messages.SosMark
import chat.inly.messenger.services.linkpreview.LinkPreviewDraft
import chat.inly.messenger.services.maps.MapTiles
import chat.inly.messenger.services.stickers.StickerStore
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.time.LocalDate

/** Наибольшая ширина пузыря: доля от читаемой колонки, чтобы длинные сообщения не растягивались на окно. */
private const val BUBBLE_WIDTH_SHARE = 0.75f

/** Соотношение сторон фото, если сервер не прислал размеры кадра. */
private const val DEFAULT_PHOTO_ASPECT = 1.5f

/**
 * Правая панель: переписка. [title] — имя выбранного контакта (`null` — чат не выбран), [messages] — лента
 * старыми первыми, [onSend] — отправить текст, [onAttach] — отправить файл по пути (кнопка и перетаскивание),
 * [onOpenAttachment] — открыть файл вложения системой, [onDownload] — скачать вложение с сервера,
 * [attachmentPath] — где лежит файл вложения на этом компьютере (папку задаёт DesktopGraph),
 * [onCall] — позвонить выбранному контакту, [onVideoCall] — видеозвонок, [label] — записанное имя контакта
 * (`null` — имени нет), [onRename] — записать имя из диалога «Как записать?» (C-0042), [photo] — фото собеседника
 * (`null` — фото нет, аватарка показывает буквы), [pinnedIds] — закреплённые сообщения чата (C-0056),
 * [onPin] — закрепить/открепить, [onUnpinAll] — открепить все. Группа (C-0051): [isGroup] — чат группы,
 * [subtitle] — подпись под названием («N участников»), [canWrite] — я ещё участник (иначе поле ввода заменено
 * подписью), [senderTitle] — имя отправителя входящего сообщения, [onLeave] — выход из группы после подтверждения.
 * Упоминания (C-0052): [mentionCandidates] — участники для «@»-списка по запросу, [onSendMentions] — отправка с
 * упоминаниями, [myMemberId] — мой `member_id` (упоминание меня подсвечено ярче).
 */
@Composable
fun ChatPane(
    title: String?,
    messages: List<ChatMessage>,
    onSend: (String) -> Unit,
    initialDraft: String = "",
    onDraftChange: (String) -> Unit = {},
    onAttach: (String) -> Unit = {},
    onOpenAttachment: (ChatMessage) -> Unit = {},
    onDownload: (String) -> Unit = {},
    attachmentPath: (String) -> File = ::attachmentFile,
    onCall: () -> Unit = {},
    onVideoCall: () -> Unit = {},
    label: String? = null,
    onRename: (String) -> Unit = {},
    photo: AvatarPhoto? = null,
    isGroup: Boolean = false,
    subtitle: String? = null,
    disappearing: Boolean = false,
    canWrite: Boolean = true,
    senderTitle: (ChatMessage) -> String? = { null },
    onLeave: () -> Unit = {},
    pinnedIds: List<String> = emptyList(),
    onPin: (String, Boolean) -> Unit = { _, _ -> },
    onUnpinAll: () -> Unit = {},
    onSendScheduledNow: (String) -> Unit = {},
    onDeleteScheduled: (String) -> Unit = {},
    onPollVote: (String, List<Int>) -> Unit = { _, _ -> },
    shoppingKey: String? = null,
    arrivalKey: String? = null,
    onArrival: (String, String) -> Unit = { _, _ -> },
    onArrivalRetry: (ChatMessage) -> Unit = {},
    onShopping: (String, chat.inly.messenger.models.messages.ShoppingChange) -> Unit = { _, _ -> },
    onShoppingRetry: (String, List<String>) -> Unit = { _, _ -> },
    calendar: DesktopCalendar? = null,
    albums: DesktopAlbums? = null,
    calendarReminders: Map<String, CalendarReminder> = emptyMap(),
    onPollClose: (String) -> Unit = {},
    focusMessageId: String? = null,
    onFocusHandled: () -> Unit = {},
    mentionCandidates: (String) -> List<MentionCandidate> = { emptyList() },
    onSendMentions: (String, List<chat.inly.messenger.models.messages.ChatMention>) -> Unit = { text, _ -> onSend(text) },
    myMemberId: String? = null,
    members: Set<String>? = null,
    linkPreview: LinkPreviewDraft? = null,
    linkLoading: String? = null,
    onDismissLinkPreview: () -> Unit = {},
    onOpenLink: (String) -> Unit = {},
    groupCall: chat.inly.messenger.services.groupcall.GroupCallInfo? = null,
    mapTiles: MapTiles? = null,
    stickers: StickerStore? = null,
    onSendSticker: (ChatSticker) -> Unit = {},
    onKeepSticker: (ChatMessage) -> Unit = {},
    chatId: String? = title,
    simpleMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    if (title == null) {
        Box(
            modifier = modifier.fillMaxSize().desktopBackdrop(),
            contentAlignment = Alignment.Center,
        ) {
            // Пустое состояние (C-0063): знак Inly, приглашение выбрать чат и откуда берутся переписки.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
            ) {
                DesktopIconImage(icon = DesktopIcon.MARK, tint = colors.accent.copy(alpha = InlyOpacity.chipFill * 2), size = InlySize.markIllustration)
                Text(
                    text = DesktopStrings.pickChat,
                    style = InlyDesktop.typography.style(InlyTextStyle.HEADLINE),
                    color = colors.textPrimary,
                )
                Text(
                    text = DesktopStrings.pickChatHint,
                    style = InlyDesktop.typography.style(InlyTextStyle.SUBHEADLINE),
                    color = colors.textSecondary,
                )
            }
        }
        return
    }
    // Лента без своих отложенных (C-0069): они в плашке над полем ввода, по возрастанию времени отправки.
    val feed = remember(messages, members) { hideLeft(messages, members).filterNot { it.isUnsent } }
    val scheduled = remember(messages) { scheduledOf(messages) }
    // Черновик (C-0046): свой у каждого чата, сохраняется в настройках и возвращается при открытии чата.
    var draft by remember(chatId) { mutableStateOf(initialDraft) }
    // Выбранные в «@»-списке участники (C-0052): по ним при отправке ищутся «@Имя» в тексте.
    var picked by remember(chatId) { mutableStateOf(listOf<MentionCandidate>()) }
    // Диалог имени: открыт кнопкой «Переименовать» в шапке; введённое имя уходит в onRename.
    var renameOpen by remember(chatId) { mutableStateOf(false) }
    var shoppingOpen by remember(shoppingKey) { mutableStateOf(false) }
    var calendarOpen by remember(shoppingKey) { mutableStateOf(false) }
    var albumsOpen by remember(shoppingKey) { mutableStateOf(false) }
    // Подтверждение выхода из группы (C-0051): открыто кнопкой «Выйти из группы» в шапке.
    var leaveOpen by remember(chatId) { mutableStateOf(false) }
    // Сообщение, открытое на карте (C-0118).
    var placeOf by remember(chatId) { mutableStateOf<String?>(null) }
    placeOf?.let { opened ->
        LocationMapDialog(
            places = shownPlaces(feed, opened),
            nameOf = { if (it.outgoing) DesktopStrings.me else senderTitle(it) ?: title },
            tiles = mapTiles,
            onDismiss = { placeOf = null },
        )
    }
    // Положение ленты: плашка закрепа прокручивает к сообщению.
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Закреплённые этого чата, самые новые первыми.
    val pinned = remember(feed, pinnedIds) { pinnedOf(feed, pinnedIds) }
    Column(modifier = modifier.fillMaxSize().desktopBackdrop(InlyPattern.CHAT)) {
        // Шапка чата: аватарка и имя слева, иконки «Позвонить», «Видео», «Переименовать» справа (C-0063).
        // В группе (C-0051) под названием — «N участников», а справа вместо звонков — «Выйти из группы».
        Row(
            modifier = Modifier.fillMaxWidth().background(colors.screenBackground)
                .heightIn(min = InlySize.markHeader + InlySpacing.s)
                .padding(start = InlySpacing.l, end = InlySpacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        ) {
            // Аватарка шапки меньше строки списка: шапка сама компактная (токен кита, не литерал).
            DesktopAvatar(name = title, photo = photo, size = InlySize.roundButton)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs)) {
                Text(
                    // Таймер исчезающих включён (C-0068) — ⏱ у названия; менять его — с телефона (ADR-075 п.7).
                    text = if (disappearing) "$title ⏱" else title,
                    style = InlyDesktop.typography.style(InlyTextStyle.HEADLINE),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // Подпись под названием: «N участников» или «Ты больше не участник» — только у группы.
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!simpleMode && canWrite && arrivalKey != null && !shoppingOpen && !calendarOpen && !albumsOpen) ArrivalMenu(arrivalKey, onArrival)
            if (!isGroup) {
                DesktopIconButton(DesktopIcon.CALL, DesktopStrings.call, onCall, colors.accent)
                DesktopIconButton(DesktopIcon.VIDEO, DesktopStrings.videoCall, onVideoCall, colors.accent)
                DesktopIconButton(DesktopIcon.RENAME, DesktopStrings.rename, { renameOpen = true }, colors.accent)
            } else if (canWrite && simpleMode) {
                androidx.compose.runtime.key(chatId) { SimpleGroupMenu { leaveOpen = true } }
            } else if (canWrite) {
                if (shoppingKey != null) {
                    TextButton(onClick = { calendarOpen = false; albumsOpen = false; shoppingOpen = true }) {
                        Text(DesktopStrings.shopping, color = colors.accent, maxLines = 1)
                    }
                    TextButton(onClick = { shoppingOpen = false; albumsOpen = false; calendarOpen = true }) {
                        Text(DesktopStrings.calendarTitle, color = colors.accent, maxLines = 1)
                    }
                    TextButton(onClick = { shoppingOpen = false; calendarOpen = false; albumsOpen = true }) {
                        Text(DesktopStrings.albumsTitle, color = colors.accent, maxLines = 1)
                    }
                }
                // Выход из группы: подтверждение появляется полосой над полем ввода, как отказ сети.
                TextButton(
                    onClick = { leaveOpen = true },
                    modifier = Modifier.heightIn(min = InlySize.buttonCompact),
                ) {
                    Text(
                        text = DesktopStrings.leaveGroup,
                        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                        color = colors.error,
                        maxLines = 1,
                    )
                }
            }
        }
        HorizontalDivider(thickness = InlySize.hairline, color = colors.surfaceCardStroke)
        if (shoppingOpen && shoppingKey != null && isGroup && canWrite) {
            ShoppingPane(
                list = remember(messages) { chat.inly.messenger.models.messages.ShoppingList.from(messages) },
                onChange = { onShopping(shoppingKey, it) },
                onRetry = { onShoppingRetry(shoppingKey, it) },
                onDismiss = { shoppingOpen = false },
                disappearing = disappearing,
            )
            return@Column
        }
        if (calendarOpen && shoppingKey != null && calendar != null && isGroup && canWrite) {
            CalendarPane(
                calendar = remember(messages) { GroupCalendar.from(messages) },
                reminders = remember(calendarReminders, shoppingKey) {
                    // Выбор только этой группы, по id события.
                    val prefix = CalendarReminder.prefix(shoppingKey)
                    calendarReminders.filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }
                },
                onSave = { saved, reminder -> calendar.save(shoppingKey, saved, reminder) },
                onRemove = { calendar.remove(shoppingKey, it) },
                onRetry = { calendar.retry(shoppingKey, it) },
                onDismiss = { calendarOpen = false },
                canShare = calendar.missing(shoppingKey, messages).isNotEmpty(),
                onShare = { calendar.share(shoppingKey) },
                disappearing = disappearing,
            )
            return@Column
        }
        if (albumsOpen && shoppingKey != null && albums != null && isGroup && canWrite) {
            AlbumsPane(
                albums = remember(messages) { GroupAlbums.from(messages) },
                photos = remember(messages) { messages.filter { it.canJoinAlbum }.sortedByDescending { it.createdAt } },
                onChange = { albums.change(shoppingKey, it) },
                onOpen = { photo ->
                    photo.source?.let { if (photo.localFile != null) onOpenAttachment(it) else onDownload(it.id) }
                },
                onRetry = { albums.retry(shoppingKey, it) },
                onDismiss = { albumsOpen = false },
                canShare = albums.canShare(shoppingKey, messages),
                onShare = { albums.share(shoppingKey) },
                disappearing = disappearing,
                fileOf = attachmentPath,
            )
            return@Column
        }
        if (simpleMode && canWrite) {
            SimpleChatActions(
                arrivalKey, onArrival, shoppingKey.takeIf { isGroup },
                onCalendar = { calendarOpen = true }, onAlbums = { albumsOpen = true }, onShopping = { shoppingOpen = true },
            )
        }
        PinnedBar(
            pinned = pinned,
            onShow = { id ->
                val position = feed.indexOfFirst { it.id == id }
                if (position >= 0) scope.launch { listState.animateScrollToItem(position) }
            },
            onUnpin = { id -> onPin(id, false) },
            onUnpinAll = onUnpinAll,
        )
        // Состав и звонок приходят разными потоками. Не показывать старый звонок уже исключённому участнику.
        if (isGroup && canWrite) GroupCallBar(groupCall)
        ChatFeed(
            messages = feed,
            listState = listState,
            pinnedIds = pinnedIds.toSet(),
            onPin = onPin,
            attachmentPath = attachmentPath,
            onAttach = onAttach,
            onOpenAttachment = onOpenAttachment,
            onDownload = onDownload,
            isGroup = isGroup,
            senderTitle = senderTitle,
            peerName = title.takeUnless { isGroup },
            onArrivalRetry = onArrivalRetry.takeIf { arrivalKey != null && canWrite },
            myMemberId = myMemberId,
            onOpenLink = onOpenLink,
            onPollVote = onPollVote,
            onPollClose = onPollClose,
            stickers = stickers,
            onKeepSticker = onKeepSticker,
            onShowPlace = { placeOf = it.id },
            modifier = Modifier.weight(1f),
        )
        // Сообщение из поиска (C-0045): эффект объявлен после ленты — запускается позже её прокрутки вниз и перебивает её.
        LaunchedEffect(focusMessageId, feed.isEmpty()) {
            val position = focusMessageId?.let { id -> feed.indexOfFirst { it.id == id } } ?: -1
            if (position >= 0) {
                withFrameNanos { }
                listState.scrollToItem(position)
                onFocusHandled()
            }
        }
        // Выход из группы (C-0051): вопрос и две кнопки — вышедшему писать уже нельзя.
        if (leaveOpen) {
            LeaveConfirmStrip(
                onConfirm = {
                    leaveOpen = false
                    onLeave()
                },
                onCancel = { leaveOpen = false },
            )
        }
        // Меня больше нет в группе: вместо поля ввода — подпись, история переписки остаётся видна.
        if (canWrite) {
            // «@»-список участников группы над полем ввода (C-0052).
            val query = if (isGroup) mentionQuery(draft) else null
            val suggestions = query?.let(mentionCandidates).orEmpty()
            // Плашка превью ссылки (C-0053): готовое превью или «Загрузка превью…», крестик убирает.
            if (linkPreview != null || linkLoading != null) {
                LinkPreviewBar(linkPreview, linkLoading, attachmentPath, onDismissLinkPreview)
            }
            if (suggestions.isNotEmpty()) {
                MentionSuggestions(suggestions) { candidate ->
                    draft = withMention(draft, candidate)
                    picked = picked + candidate
                    onDraftChange(draft)
                }
            }
            ScheduledBar(scheduled, onSendScheduledNow, onDeleteScheduled)
            ChatInput(
                draft = draft,
                onDraftChange = {
                    draft = it
                    onDraftChange(it)
                },
                onAttach = onAttach,
                stickers = stickers,
                onSendSticker = onSendSticker,
                onSend = {
                    val text = draft.trim()
                    if (text.isNotEmpty()) {
                        onSendMentions(text, if (isGroup) mentionsIn(text, picked) else emptyList())
                        draft = ""
                        picked = emptyList()
                    }
                },
            )
        } else {
            NoWriteBar()
        }
    }
    if (renameOpen) {
        NameDialog(
            title = DesktopStrings.nameTitle,
            initial = label.orEmpty(),
            onSave = { name ->
                onRename(name)
                renameOpen = false
            },
            onDismiss = { renameOpen = false },
        )
    }
}

/**
 * Лента сообщений: пузыри по сторонам, автопрокрутка к последнему, колонка по центру (ADR-049).
 * Лента принимает файлы, перетащенные из Finder или Проводника: каждый уходит в [onAttach].
 * В группе (C-0051) над пузырём — имя отправителя (у первого из подряд идущих), под пузырём — сводка реакций.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun ChatFeed(
    messages: List<ChatMessage>,
    listState: LazyListState,
    pinnedIds: Set<String>,
    onPin: (String, Boolean) -> Unit,
    attachmentPath: (String) -> File,
    onAttach: (String) -> Unit,
    onOpenAttachment: (ChatMessage) -> Unit,
    onDownload: (String) -> Unit,
    isGroup: Boolean = false,
    senderTitle: (ChatMessage) -> String? = { null },
    peerName: String? = null,
    onArrivalRetry: ((ChatMessage) -> Unit)? = null,
    myMemberId: String? = null,
    onOpenLink: (String) -> Unit = {},
    onPollVote: (String, List<Int>) -> Unit = { _, _ -> },
    onPollClose: (String) -> Unit = {},
    onKeepSticker: (ChatMessage) -> Unit = {},
    stickers: StickerStore? = null,
    onShowPlace: (ChatMessage) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // Новое сообщение — лента уходит к нему вниз.
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }
    // SOS, по которым пришёл отбой (C-0117).
    val endedSos = remember(messages) { SosMark.ended(messages) }
    // Приём файлов перетаскиванием: Compose Desktop отдаёт список путей DragData.FilesList.
    val dropTarget = remember(onAttach) {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                val files = (event.dragData() as? DragData.FilesList)?.readFiles().orEmpty()
                files.forEach(onAttach)
                return files.isNotEmpty()
            }
        }
    }
    Box(
        modifier = modifier.fillMaxWidth().dragAndDropTarget(
            shouldStartDragAndDrop = { event -> event.dragData() is DragData.FilesList },
            target = dropTarget,
        ),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.widthIn(max = InlySize.readableWidth).fillMaxWidth().fillMaxHeight(),
            contentPadding = PaddingValues(InlySpacing.l),
            // Немного сообщений прижимаются к полю ввода, как в ленте мобильного клиента.
            verticalArrangement = Arrangement.spacedBy(InlySpacing.xs, Alignment.Bottom),
        ) {
            itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                // Разделитель дня (C-0063): над первым сообщением каждого дня.
                val day = TimeLabels.day(message.createdAt)
                if (index == 0 || TimeLabels.day(messages[index - 1].createdAt) != day) DaySeparator(day)
                // Строка таймера исчезающих (C-0068): по центру, без пузыря и меню.
                val timer = message.disappearSet
                if (timer != null) {
                    val name = if (isGroup) senderTitle(message) else peerName
                    ServiceLine(DesktopStrings.disappearLine(timer, message.outgoing, name))
                    return@itemsIndexed
                }
                // Закреплено ли сообщение: в меню правого щелчка «Открепить» вместо «Закрепить».
                val isPinned = message.id in pinnedIds || message.clientId in pinnedIds
                // Имя отправителя группы: только у первого сообщения серии (C-0051).
                val senderName = if (isGroup) senderNameAt(messages, index, senderTitle) else null
                // Сводка реакций участников: в личном чате реакции показываются как раньше — не здесь.
                val reactions = if (isGroup) reactionSummary(message.memberReactions) else null
                ContextMenuArea(
                    items = {
                        if (message.deleted) {
                            emptyList()
                        } else {
                            listOfNotNull(
                                ContextMenuItem(if (isPinned) DesktopStrings.unpin else DesktopStrings.pin) {
                                    onPin(message.id, !isPinned)
                                },
                                // Свой стикер собеседника — себе, если картинка уже здесь (C-0126).
                                message.attachment?.takeIf { it.stickerEmoji != null && it.isLocal }?.let {
                                    ContextMenuItem(DesktopStrings.stickerKeep) { onKeepSticker(message) }
                                },
                            )
                        }
                    },
                ) {
                    MessageBubble(
                        message = message,
                        attachmentPath = attachmentPath,
                        onOpenAttachment = onOpenAttachment,
                        onDownload = onDownload,
                        isPinned = isPinned,
                        senderName = senderName,
                        reactions = reactions,
                        onArrivalRetry = onArrivalRetry,
                        myMemberId = myMemberId,
                        onOpenLink = onOpenLink,
                        onPollVote = { choices -> onPollVote(message.id, choices) },
                        onPollClose = { onPollClose(message.id) },
                        stickers = stickers,
                        onShowPlace = onShowPlace,
                        sosEnded = message.displaySos?.let { it.kind == SosKind.ON && (message.outgoing to it.id) in endedSos } == true,
                    )
                }
            }
        }
    }
}

/**
 * Пузырь сообщения: своё справа акцентом, чужое слева карточкой; вложение — над подписью.
 * [senderName] — имя отправителя группы над текстом, [reactions] — сводка реакций участников под пузырём.
 */
@Composable
private fun MessageBubble(
    message: ChatMessage,
    attachmentPath: (String) -> File,
    onOpenAttachment: (ChatMessage) -> Unit,
    onDownload: (String) -> Unit,
    isPinned: Boolean = false,
    senderName: String? = null,
    reactions: String? = null,
    onArrivalRetry: ((ChatMessage) -> Unit)? = null,
    myMemberId: String? = null,
    onOpenLink: (String) -> Unit = {},
    onPollVote: (List<Int>) -> Unit = {},
    onPollClose: () -> Unit = {},
    stickers: StickerStore? = null,
    onShowPlace: (ChatMessage) -> Unit = {},
    sosEnded: Boolean = false,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Крупные карточки: отметка (C-0121) и геопозиция (C-0118).
    val meta = @Composable { MessageMeta(message = message, isPinned = isPinned, onCard = true) }
    message.displayArrival?.let { mark ->
        ArrivalCard(message, mark, senderName, reactions, onArrivalRetry, meta)
        return
    }
    message.displaySos?.let { mark ->
        SosCard(message, mark, sosEnded, reactions, meta)
        return
    }
    message.displayLocation?.let { place ->
        LocationCard(message, place, senderName, reactions, { onShowPlace(message) }, meta)
        return
    }
    // Стикер (C-0072): картинка без пузыря, время под ней.
    val sticker = message.displaySticker
    if (sticker != null && stickers != null) {
        StickerBubble(message, isPinned, senderName, reactions) { StickerImage(sticker, stickers, STICKER_SIZE) }
        return
    }
    // Свой стикер (C-0126): вложение-картинка в том же виде, пока её нет — эмодзи.
    val own = message.attachment?.takeUnless { message.deleted }
    if (own?.stickerEmoji != null) {
        val file = own.localFile?.let(attachmentPath)?.takeIf { it.isFile }
        StickerBubble(message, isPinned, senderName, reactions) { OwnStickerImage(own.stickerEmoji.orEmpty(), file, STICKER_SIZE) }
        return
    }
    // Опрос (C-0070): карточка вместо запасного текста «📊 вопрос».
    val poll = message.poll?.takeUnless { message.deleted }
    // Превью ссылки (C-0053): картинка превью — вложение сообщения, она рисуется в карточке, а не фото.
    val linkPreview = message.displayLinkPreview
    // Вложение удалённого сообщения не показываем: файла у собеседников уже нет.
    val attachment = message.attachment?.takeUnless { message.deleted || message.attachmentIsLinkImage }
    // Текст: удалённое у всех показывается пометкой; у вложения текст — подпись, её может не быть
    // (само вложение показывает строка «📎 имя · размер» ниже).
    val text = when {
        message.deleted -> DesktopStrings.deletedMessage
        poll != null -> ""
        !message.displayText.isNullOrBlank() -> message.displayText.orEmpty()
        else -> ""
    }
    // Своё сообщение — справа, чужое — слева, как в ките (хвостик у той стороны, где пузырь).
    val alignment = if (message.outgoing) Alignment.CenterEnd else Alignment.CenterStart
    // Сторона подписи под пузырём: сводка реакций стоит под пузырём с той же стороны.
    val side = if (message.outgoing) Alignment.End else Alignment.Start
    // Угол со стороны хвостика острее: пузырь «смотрит» на своего отправителя.
    // Острый только нижний угол у хвостика, как у пузыря кита (C-0063: раньше острыми были оба — «обрубок»).
    val shape = if (message.outgoing) {
        RoundedCornerShape(
            topStart = InlyRadius.banner,
            topEnd = InlyRadius.banner,
            bottomEnd = InlyRadius.stripe,
            bottomStart = InlyRadius.banner,
        )
    } else {
        RoundedCornerShape(
            topStart = InlyRadius.banner,
            topEnd = InlyRadius.banner,
            bottomEnd = InlyRadius.banner,
            bottomStart = InlyRadius.stripe,
        )
    }
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = alignment) {
        Column(
            horizontalAlignment = side,
            verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = InlySize.readableWidth * BUBBLE_WIDTH_SHARE)
                    .background(if (message.outgoing) colors.accent else colors.surfaceCard, shape)
                    // «Высокий контраст» (C-0126): белый пузырь на белом фоне виден только с границей.
                    .then(if (InlyDesktop.plainBackdrop) Modifier.border(InlySize.hairline, colors.surfaceCardStroke, shape) else Modifier)
                    .padding(start = InlySpacing.m, end = InlySpacing.m, top = InlySpacing.s, bottom = InlySpacing.xs),
                verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
            ) {
                // Имя отправителя группы: мелким шрифтом цветом акцента кита (C-0051).
                if (senderName != null) {
                    Text(
                        text = senderName,
                        style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD),
                        color = colors.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (attachment != null) {
                    AttachmentBody(
                        attachment = attachment,
                        message = message,
                        attachmentPath = attachmentPath,
                        onOpenAttachment = onOpenAttachment,
                        onDownload = onDownload,
                    )
                }
                if (text.isNotEmpty()) {
                    Text(
                        text = mentionText(text, if (message.deleted) emptyList() else message.displayMentions, myMemberId, message.outgoing),
                        style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                        color = if (message.outgoing) colors.onAccent else colors.textPrimary,
                    )
                }
                if (poll != null) {
                    PollCard(message = message, poll = poll, myMemberId = myMemberId, onVote = onPollVote, onClose = onPollClose)
                }
                if (linkPreview != null) {
                    LinkPreviewCard(
                        preview = linkPreview,
                        image = message.attachment?.takeIf { message.attachmentIsLinkImage },
                        outgoing = message.outgoing,
                        attachmentPath = attachmentPath,
                        onDownload = onDownload,
                        onOpen = { onOpenLink(linkPreview.url) },
                    )
                }
                MessageMeta(message = message, isPinned = isPinned, modifier = Modifier.align(Alignment.End))
            }
            if (message.arrival) ArrivalStatus(message, onArrivalRetry)
            // Сводка реакций участников под пузырём: «👍 2 ❤️ 1» (C-0051).
            if (reactions != null) {
                Text(
                    text = reactions,
                    style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = InlySpacing.xs),
                )
            }
        }
    }
}

/** Низ пузыря (C-0063): метка закрепа, время и, у своего, значок доставки — как MetaRow кита. */
@Composable
private fun MessageMeta(message: ChatMessage, isPinned: Boolean, modifier: Modifier = Modifier, onCard: Boolean = false) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Вторичный цвет поверх пузыря: на акценте — приглушённый onAccent, на карточке — textSecondary.
    // Плашка стикера (C-0072) — цвета карточки и у своего.
    val tint = if (message.outgoing && !onCard) colors.onAccent.copy(alpha = InlyOpacity.partial) else colors.textSecondary
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
    ) {
        if (isPinned) DesktopIconImage(icon = DesktopIcon.PIN, tint = tint, size = InlySize.iconSmall, description = DesktopStrings.pin)
        if (message.editedAt != null && !message.deleted && message.location == null) {
            Text(DesktopStrings.edited, style = InlyDesktop.typography.style(InlyTextStyle.CAPTION), color = tint, maxLines = 1)
        }
        // Исчезающее (C-0068): ⏱ перед временем.
        if ((message.disappearS ?: 0) > 0) {
            Text("⏱", style = InlyDesktop.typography.style(InlyTextStyle.CAPTION), color = tint, maxLines = 1)
        }
        Text(TimeLabels.clock(message.createdAt), style = InlyDesktop.typography.style(InlyTextStyle.CAPTION), color = tint, maxLines = 1)
        if (message.outgoing) {
            val icon = when {
                message.waitingForNetwork -> DesktopIcon.SENDING
                message.delivery == MessageDelivery.FAILED -> DesktopIcon.FAILED
                message.delivery == MessageDelivery.SENDING -> DesktopIcon.SENDING
                message.deliveredAt != null || message.readAt != null -> DesktopIcon.DELIVERED
                else -> DesktopIcon.SENT
            }
            DesktopIconImage(
                icon = icon,
                tint = if (icon == DesktopIcon.FAILED) colors.error else tint,
                size = InlySize.iconSmall,
            )
        }
    }
}

/** Строка таймера исчезающих в ленте (C-0068): мелкий серый текст по центру, как разделитель дня. */
@Composable
private fun ServiceLine(text: String) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Box(modifier = Modifier.fillMaxWidth().padding(vertical = InlySpacing.xxs), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

/** Разделитель дня в ленте: капсула «Сегодня» / «Вчера» / «13 ноября» по центру (как InlyDaySeparator кита). */
@Composable
private fun DaySeparator(day: LocalDate) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Box(modifier = Modifier.fillMaxWidth().padding(vertical = InlySpacing.xs), contentAlignment = Alignment.Center) {
        Text(
            text = TimeLabels.dayTitle(day),
            style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD),
            color = colors.textSecondary,
            modifier = Modifier.background(colors.controlFill, InlyRadius.capsule)
                .padding(horizontal = InlySpacing.badgeHorizontal, vertical = InlySpacing.xxxs),
        )
    }
}

/**
 * Вложение в пузыре: превью фото (240 dp, открывается системой), строка «📎 имя · размер», «Скачать», если файла
 * на компьютере нет, а на сервере он ещё лежит, и полоска передачи, пока файл грузится или скачивается.
 */
@Composable
private fun AttachmentBody(
    attachment: ChatAttachment,
    message: ChatMessage,
    attachmentPath: (String) -> File,
    onOpenAttachment: (ChatMessage) -> Unit,
    onDownload: (String) -> Unit,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Файл на этом компьютере: только его можно открыть системой и показать превью.
    val local = attachment.localFile?.let(attachmentPath)?.takeIf { file -> file.isFile }
    // Кружок (C-0054): круг с первым кадром, открывается плеером; «Скачать» и полоска передачи — как у файла.
    if (attachment.videoNote && attachment.isSquareVideo) {
        VideoNoteCircle(attachment, local) { onOpenAttachment(message) }
        TransferControls(attachment, message, local, onDownload)
        return
    }
    // Превью фото читается один раз на файл и его дату изменения (файлы вложений небольшие: до 2048 px).
    val preview: ImageBitmap? = if (attachment.kind == AttachmentKind.IMAGE && local != null) {
        remember(local.path, local.lastModified()) {
            runCatching { local.inputStream().use { stream -> loadImageBitmap(stream) } }.getOrNull()
        }
    } else {
        null
    }
    if (preview != null && local != null) {
        Image(
            bitmap = preview,
            contentDescription = attachment.name ?: DesktopStrings.attachment,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(InlySize.mediaWidth)
                .height(previewHeight(attachment))
                .clip(RoundedCornerShape(InlyRadius.capture))
                .clickable { onOpenAttachment(message) },
        )
    }
    // Строка файла (C-0063): иконка в круге и имя с размером, вместо «📎 имя · размер»; у фото с превью её нет.
    val onBubble = if (message.outgoing) colors.onAccent else colors.textPrimary
    if (preview == null) Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        modifier = Modifier.clip(InlyRadius.captureShape).clickable(enabled = local != null) { onOpenAttachment(message) },
    ) {
        Box(
            modifier = Modifier.size(InlySize.roundButton)
                .background(if (message.outgoing) colors.onAccent.copy(alpha = InlyOpacity.chipFill) else colors.accent.copy(alpha = InlyOpacity.chipFill), InlyRadius.circle),
            contentAlignment = Alignment.Center,
        ) {
            DesktopIconImage(icon = DesktopIcon.FILE, tint = if (message.outgoing) colors.onAccent else colors.accent)
        }
        Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs)) {
            Text(
                text = attachment.name ?: DesktopStrings.attachment,
                style = InlyDesktop.typography.style(InlyTextStyle.SUBHEADLINE_EMPHASIZED),
                color = onBubble,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = sizeLabel(attachment.size),
                style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                color = if (message.outgoing) colors.onAccent.copy(alpha = InlyOpacity.partial) else colors.textSecondary,
                maxLines = 1,
            )
        }
    }
    TransferControls(attachment, message, local, onDownload)
}

/** «Скачать», пока файла нет на компьютере, и полоска передачи. */
@Composable
private fun TransferControls(attachment: ChatAttachment, message: ChatMessage, local: File?, onDownload: (String) -> Unit) {
    val colors = InlyDesktop.colors
    if (local == null && attachment.available) {
        TextButton(
            onClick = { onDownload(message.id) },
            modifier = Modifier.heightIn(min = InlySize.buttonCompact),
        ) {
            Text(
                text = DesktopStrings.download,
                style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                color = if (message.outgoing) colors.onAccent else colors.accent,
            )
        }
    }
    if (attachment.transfer != AttachmentTransfer.IDLE) {
        // Полоска передачи: заполнение по доле, тонкая — как полоса голосового в ките.
        val track = if (message.outgoing) colors.onAccent.copy(alpha = InlyOpacity.partial) else colors.progressTrack
        Box(
            // Ширина полоски — как у превью: fillMaxWidth растягивал пузырь на всю ленту.
            modifier = Modifier.width(InlySize.mediaWidth).height(InlySize.voiceTrackHeight)
                .clip(InlyRadius.stripeShape)
                .background(track),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(attachment.progress.coerceIn(0f, 1f)).fillMaxHeight()
                    .background(if (message.outgoing) colors.onAccent else colors.accent),
            )
        }
    }
}

/** Высота превью фото: по размерам кадра с сервера, иначе 3:2 — лента не «прыгает» от кадра к кадру. */
private fun previewHeight(attachment: ChatAttachment): Dp {
    val width = attachment.width?.takeIf { value -> value > 0 }
    val height = attachment.height?.takeIf { value -> value > 0 }
    val aspect = if (width != null && height != null) {
        (width.toFloat() / height).coerceIn(InlySize.mediaMinAspect, InlySize.mediaMaxAspect)
    } else {
        DEFAULT_PHOTO_ASPECT
    }
    return InlySize.mediaWidth / aspect
}

/**
 * Поле ввода одной капсулой (C-0063, как InlyComposer кита): скрепка слева выбирает файл, круглая кнопка отправки
 * справа; Enter отправляет, Shift+Enter переносит строку.
 */
@Composable
private fun ChatInput(
    draft: String,
    onDraftChange: (String) -> Unit,
    onAttach: (String) -> Unit,
    onSend: () -> Unit,
    stickers: StickerStore? = null,
    onSendSticker: (ChatSticker) -> Unit = {},
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Открыт выбор стикера (C-0072).
    var pickerOpen by remember { mutableStateOf(false) }
    // Есть что отправить: кнопка залита акцентом, иначе — приглушена.
    val canSend = draft.isNotBlank()
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Row(
            modifier = Modifier.widthIn(max = InlySize.readableWidth).fillMaxWidth()
                .padding(start = InlySpacing.l, end = InlySpacing.l, top = InlySpacing.xs, bottom = InlySpacing.l)
                .heightIn(min = InlySize.composerMinHeight)
                .background(colors.surfaceCard, InlyRadius.cardShape)
                .border(InlySize.hairline, colors.surfaceCardStroke, InlyRadius.cardShape)
                .padding(horizontal = InlySpacing.xxs, vertical = InlySpacing.xxs),
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
            verticalAlignment = Alignment.Bottom,
        ) {
            DesktopIconButton(DesktopIcon.ATTACH, DesktopStrings.attach, { chooseFiles(onAttach) }, colors.textSecondary)
            if (stickers != null) {
                Box {
                    DesktopIconButton(DesktopIcon.STICKER, DesktopStrings.stickers, { pickerOpen = !pickerOpen }, colors.textSecondary)
                    if (pickerOpen) {
                        StickerPicker(
                            store = stickers,
                            onPick = { sticker ->
                                pickerOpen = false
                                onSendSticker(sticker)
                            },
                            onDismiss = { pickerOpen = false },
                        )
                    }
                }
            }
            Box(
                modifier = Modifier.weight(1f).heightIn(min = InlySize.roundButton).padding(vertical = InlySpacing.s),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = DesktopStrings.messageHint,
                        style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                        color = colors.textSecondary,
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    textStyle = InlyDesktop.typography.style(InlyTextStyle.BODY).copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accent),
                    maxLines = MAX_INPUT_LINES,
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(max = InlySize.composerMaxHeight)
                        .semantics { contentDescription = DesktopStrings.messageHint }
                        .onPreviewKeyEvent { event ->
                            // Enter отправляет; Shift+Enter остаётся переводом строки внутри поля.
                            val sends = event.type == KeyEventType.KeyDown && event.key == Key.Enter && !event.isShiftPressed
                            if (sends) onSend()
                            sends
                        },
                )
            }
            IconButton(
                onClick = onSend,
                enabled = canSend,
                modifier = Modifier.size(InlySize.roundButton)
                    .background(if (canSend) colors.accent else colors.controlFill, InlyRadius.circle),
            ) {
                DesktopIconImage(
                    icon = DesktopIcon.SEND,
                    tint = if (canSend) colors.onAccent else colors.textSecondary,
                    size = InlySize.icon,
                    description = DesktopStrings.send,
                )
            }
        }
    }
}

/** Наибольшее число строк поля ввода до прокрутки внутри него. */
private const val MAX_INPUT_LINES = 6

/**
 * Полоса подтверждения выхода из группы (C-0051): вопрос и две кнопки — как диалог «Выйти из группы?» на телефоне,
 * но без нового окна: полоса стоит там же, где поле ввода, и не закрывает переписку.
 */
@Composable
private fun LeaveConfirmStrip(onConfirm: () -> Unit, onCancel: () -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(colors.error.copy(alpha = InlyOpacity.bannerFill))
            .padding(horizontal = InlySpacing.l, vertical = InlySpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs)) {
            Text(
                text = DesktopStrings.leaveGroupQuestion,
                style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE_EMPHASIZED),
                color = colors.textPrimary,
            )
            Text(
                text = DesktopStrings.leaveGroupHint,
                style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                color = colors.textSecondary,
            )
        }
        TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = InlySize.buttonCompact)) {
            Text(
                text = DesktopStrings.cancel,
                style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = InlySize.buttonCompact)) {
            Text(
                text = DesktopStrings.leave,
                style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE_EMPHASIZED),
                color = colors.error,
                maxLines = 1,
            )
        }
    }
}

/** Подпись вместо поля ввода у группы, из которой меня убрали (C-0051): писать больше нельзя, история видна. */
@Composable
private fun NoWriteBar() {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Text(
            text = DesktopStrings.noLongerMember,
            style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
            color = colors.textSecondary,
            modifier = Modifier.widthIn(max = InlySize.readableWidth).fillMaxWidth()
                .padding(start = InlySpacing.l, end = InlySpacing.l, top = InlySpacing.s, bottom = InlySpacing.l),
        )
    }
}

/** Системный диалог выбора файлов: каждый выбранный файл уходит в [onAttach] своим путём. */
private fun chooseFiles(onAttach: (String) -> Unit) {
    val dialog = FileDialog(null as Frame?, DesktopStrings.attach, FileDialog.LOAD)
    dialog.isMultipleMode = true
    dialog.isVisible = true
    dialog.files.orEmpty().forEach { file -> onAttach(file.absolutePath) }
}

/**
 * Текст пузыря с упоминаниями (C-0052): «@Имя» — полужирным цветом акцента (на своём пузыре — onAccent),
 * упоминание меня ([myMemberId]) — ещё и подложкой акцента.
 */
@Composable
private fun mentionText(
    text: String,
    mentions: List<chat.inly.messenger.models.messages.ChatMention>,
    myMemberId: String?,
    outgoing: Boolean,
): androidx.compose.ui.text.AnnotatedString {
    val colors = InlyDesktop.colors
    return androidx.compose.ui.text.buildAnnotatedString {
        append(text)
        for (m in mentions) {
            val start = m.offset.coerceIn(0, text.length)
            val end = m.end.coerceIn(start, text.length)
            val me = myMemberId != null && m.memberId.equals(myMemberId, ignoreCase = true)
            addStyle(
                androidx.compose.ui.text.SpanStyle(
                    color = if (outgoing) colors.onAccent else colors.accent,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    background = if (me) colors.accent.copy(alpha = InlyOpacity.chipFill) else androidx.compose.ui.graphics.Color.Unspecified,
                ),
                start,
                end,
            )
        }
    }
}

/** «@»-список участников группы (C-0052): строка на участника, щелчок вставляет «@Имя ». */
@Composable
private fun MentionSuggestions(candidates: List<MentionCandidate>, onPick: (MentionCandidate) -> Unit) {
    val colors = InlyDesktop.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceCard)
            .semantics { contentDescription = DesktopStrings.mentionSuggestions }
            .padding(vertical = InlySpacing.xxs),
    ) {
        for (candidate in candidates) {
            Text(
                text = "@${candidate.name}",
                style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(candidate) }
                    .padding(horizontal = InlySpacing.m, vertical = InlySpacing.xs),
            )
        }
    }
}

/**
 * Плашка превью ссылки над полем ввода (C-0053): миниатюра, заголовок и сайт готового превью или «Загрузка превью…»
 * с хостом; крестик [onDismiss] убирает превью этой ссылки.
 */
@Composable
private fun LinkPreviewBar(
    draft: LinkPreviewDraft?,
    loading: String?,
    attachmentPath: (String) -> File,
    onDismiss: () -> Unit,
) {
    val colors = InlyDesktop.colors
    val thumbnail = draft?.image?.localFile?.let(attachmentPath)?.let { file -> rememberImage(file) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceCard)
            .padding(horizontal = InlySpacing.m, vertical = InlySpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(InlySize.hairline * 2).height(InlySize.composerMinHeight).background(colors.accent))
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(InlySize.composerMinHeight).clip(RoundedCornerShape(InlyRadius.stripe)),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = draft?.preview?.title ?: draft?.preview?.description ?: DesktopStrings.linkPreviewLoading,
                style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = draft?.preview?.site ?: loading?.let(::linkHost).orEmpty(),
                style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DesktopIconButton(DesktopIcon.CLOSE, DesktopStrings.linkPreviewDismiss, onDismiss, colors.textSecondary)
    }
}

/**
 * Карточка превью ссылки в пузыре (C-0053): полоска акцента, сайт, заголовок, описание и картинка — вложение
 * сообщения (не скачано — кнопка загрузки как у фото); щелчок открывает ссылку в браузере.
 */
@Composable
private fun LinkPreviewCard(
    preview: LinkPreview,
    image: ChatAttachment?,
    outgoing: Boolean,
    attachmentPath: (String) -> File,
    onDownload: (String) -> Unit,
    onOpen: () -> Unit,
) {
    val colors = InlyDesktop.colors
    val main = if (outgoing) colors.onAccent else colors.textPrimary
    val accent = if (outgoing) colors.onAccent else colors.accent
    val local = image?.localFile?.let(attachmentPath)?.takeIf { it.isFile }
    val bitmap = local?.let { rememberImage(it) }
    Row(
        modifier = Modifier
            .width(InlySize.mediaWidth)
            .clip(RoundedCornerShape(InlyRadius.stripe))
            .clickable(onClick = onOpen)
            .semantics { contentDescription = DesktopStrings.linkPreviewOpen }
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
    ) {
        Box(modifier = Modifier.width(InlySize.hairline * 2).fillMaxHeight().background(accent))
        Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs)) {
            preview.site?.let {
                Text(it, style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD), color = accent, maxLines = 1)
            }
            preview.title?.let {
                Text(
                    it,
                    style = InlyDesktop.typography.style(InlyTextStyle.BODY_EMPHASIZED),
                    color = main,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            preview.description?.let {
                Text(
                    it,
                    style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                    color = main,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(previewHeight(image)).clip(RoundedCornerShape(InlyRadius.stripe)),
                )
            } else if (image?.serverId != null && image.available) {
                Text(
                    text = DesktopStrings.download,
                    style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD),
                    color = accent,
                    modifier = Modifier.clickable { image.serverId?.let(onDownload) },
                )
            }
        }
    }
}

/** Картинка файла [file], прочитанная один раз на путь и дату изменения; не читается — `null`. */
@Composable
private fun rememberImage(file: File): ImageBitmap? = remember(file.path, file.lastModified()) {
    runCatching { file.inputStream().use { stream -> loadImageBitmap(stream) } }.getOrNull()
}

/** Хост ссылки без `www.` для плашки «Загрузка превью…». */
private fun linkHost(url: String): String =
    runCatching { java.net.URI(url).host }.getOrNull()?.removePrefix("www.").orEmpty()

/** Стикер в ленте (C-0072): картинка без фона пузыря, под ней — время и сводка реакций; имя отправителя группы — над ней. */
@Composable
private fun StickerBubble(
    message: ChatMessage,
    isPinned: Boolean,
    senderName: String?,
    reactions: String?,
    picture: @Composable () -> Unit,
) {
    val colors = InlyDesktop.colors
    val alignment = if (message.outgoing) Alignment.CenterEnd else Alignment.CenterStart
    val side = if (message.outgoing) Alignment.End else Alignment.Start
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = alignment) {
        Column(horizontalAlignment = side, verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs)) {
            if (senderName != null) {
                Text(
                    text = senderName,
                    style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD),
                    color = colors.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            picture()
            // Время на плашке карточки кита: под картинкой, со своей стороны (чужое — цвета карточки, не пузыря).
            MessageMeta(
                message = message,
                isPinned = isPinned,
                onCard = true,
                modifier = Modifier.background(colors.surfaceCard, InlyRadius.cardShape).padding(horizontal = InlySpacing.xs),
            )
            if (reactions != null) {
                Text(
                    text = reactions,
                    style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = InlySpacing.xs),
                )
            }
        }
    }
}
