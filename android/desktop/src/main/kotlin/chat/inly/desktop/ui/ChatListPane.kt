/*
 * ChatListPane.kt
 * Inly · Десктоп · Чаты · Слева
 *
 * Что делает: левая панель окна десктопа: заголовок «Чаты», меню «+» (пригласить, код, звонок по ссылке) и настройки, поиск, список контактов
 * с аватаркой (фото или буквы) и последним сообщением одной строкой, с выделением выбранного; над списком — полоса
 * переноса истории с телефона (C-0042).
 * Зачем: на десктопе список и переписка живут рядом (ADR-054), как в почте, а не на разных экранах, как на телефоне.
 * Связи: панель без состояния — данные и колбэки приходят снаружи (DesktopApp); образец вёрстки —
 * Android ChatsScreen и кит InlyContactRow.
 */
package chat.inly.desktop.ui

import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.services.devices.HistoryTransferState

/**
 * Ширина левой панели, dp. В токенах кита такого размера нет (там ширина телефона `readableWidth`),
 * поэтому ширина окна задана здесь — как требует ТЗ H-0050.
 */
private val ListPaneWidth = 300.dp

/**
 * Строка списка чатов.
 *
 * @property id идентификатор контакта.
 * @property title имя: метка пользователя или «Контакт Inly».
 * @property preview последнее сообщение одной строкой; пусто — сообщений ещё не было.
 * @property unread сколько непрочитанных чужих сообщений.
 * @property photo фото собеседника; `null` — фото нет, аватарка показывает буквы.
 * @property draft неотправленный текст; непустой показывается вместо [preview] с пометкой «Черновик:».
 * @property time время последнего сообщения: «21:14», «вчера», «пн», дата (TimeLabels.short); пусто — нет.
 * @property isGroup строка — чат группы (C-0051), а не личный: `id` — ключ `g:<id>`, фото нет.
 */
@Immutable
data class ChatListRow(
    val id: String,
    val title: String,
    val preview: String = "",
    val unread: Int = 0,
    val photo: AvatarPhoto? = null,
    val draft: String = "",
    val time: String = "",
    val isGroup: Boolean = false,
)

/**
 * Левая панель: список чатов. [onSelect] — выбран контакт, [onInvite] — «Пригласить», [onCode] — «Ввести код»,
 * [onSettings] — «Настройки», [historyTransfer] — идёт ли перенос истории с телефона, [onRetryHistory] — «Повторить».
 * [query] / [onQuery] — поиск по чатам и сообщениям (C-0045): строки уже отфильтрованы снаружи, [found] — найденные
 * сообщения, [onOpenFound] — открыть чат на сообщении.
 * Панель без состояния: всё приходит параметрами, поэтому её рисует и тест кадров.
 */
@Composable
fun ChatListPane(
    rows: List<ChatListRow>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onInvite: () -> Unit,
    onCode: () -> Unit,
    onSettings: () -> Unit = {},
    onCallByLink: () -> Unit = {},
    historyTransfer: HistoryTransferState = HistoryTransferState.IDLE,
    onRetryHistory: () -> Unit = {},
    query: String = "",
    onQuery: (String) -> Unit = {},
    found: List<FoundMessage> = emptyList(),
    onOpenFound: (FoundMessage) -> Unit = {},
    simpleChoices: List<ChatListRow>? = null,
    favorites: List<String> = emptyList(),
    onFavorite: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    // Палитра и шрифты кита.
    val colors = InlyDesktop.colors
    // Временный переход ко всем чатам не меняет ни режим, ни избранное.
    var showAll by remember(simpleChoices != null) { mutableStateOf(false) }
    if (simpleChoices != null && !showAll) {
        // Дополнительное место для слов при крупном шрифте. Оставляем место и для переписки.
        val paneWidth = (ListPaneWidth * LocalDensity.current.fontScale).coerceIn(ListPaneWidth, InlySize.readableWidth / 2)
        FavoritesPane(
            choices = simpleChoices,
            favorites = favorites,
            selectedId = selectedId,
            onSelect = onSelect,
            onFavorite = onFavorite,
            onShowAll = { showAll = true },
            onSettings = onSettings,
            modifier = modifier.width(paneWidth),
        ) {
            if (historyTransfer == HistoryTransferState.RECEIVING || historyTransfer == HistoryTransferState.FAILED) {
                HistoryStrip(historyTransfer, onRetryHistory)
            }
        }
        return
    }
    // Меню «+»: пригласить, ввести код, позвонить по ссылке — вместо трёх кнопок над списком (C-0063).
    var menuOpen by remember { mutableStateOf(false) }
    Column(
        modifier = modifier.width(ListPaneWidth).fillMaxHeight().background(colors.screenBackground)
            .padding(start = InlySpacing.s, end = InlySpacing.s, bottom = InlySpacing.s),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        // Шапка той же высоты, что шапка чата справа: заголовки колонок стоят на одной линии.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().height(InlySize.markHeader + InlySpacing.s).padding(start = InlySpacing.s),
        ) {
            Text(
                text = DesktopStrings.chats,
                style = InlyDesktop.typography.style(InlyTextStyle.SCREEN_TITLE),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Box {
                DesktopIconButton(DesktopIcon.ADD, DesktopStrings.newChat, { menuOpen = true }, colors.accent)
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    modifier = Modifier.background(colors.surfaceCard),
                ) {
                    PaneMenuItem(DesktopIcon.ADD_CONTACT, DesktopStrings.invite) { menuOpen = false; onInvite() }
                    PaneMenuItem(DesktopIcon.QR_CODE, DesktopStrings.enterCode) { menuOpen = false; onCode() }
                    PaneMenuItem(DesktopIcon.LINK, DesktopStrings.callByLink) { menuOpen = false; onCallByLink() }
                }
            }
            DesktopIconButton(DesktopIcon.SETTINGS, DesktopStrings.settings, onSettings, colors.accent)
        }
        if (simpleChoices != null) {
            SimpleAction(DesktopStrings.favorites, DesktopIcon.STAR, Modifier.fillMaxWidth()) { showAll = false }
        }
        SearchField(query = query, onQuery = onQuery)
        // Перенос истории с телефона (C-0042): полоса только пока идёт приём или когда он не удался.
        if (historyTransfer == HistoryTransferState.RECEIVING || historyTransfer == HistoryTransferState.FAILED) {
            HistoryStrip(state = historyTransfer, onRetry = onRetryHistory)
        }
        if (query.isNotBlank()) {
            SearchResults(rows = rows, selectedId = selectedId, onSelect = onSelect, found = found, onOpenFound = onOpenFound)
        } else if (rows.isEmpty()) {
            Text(
                text = DesktopStrings.emptyChats,
                style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = InlySpacing.s),
            )
        } else {
            // Новая строка сверху (контакт добавили на телефоне, свежее сообщение): ключи держат прежний первый
            // элемент на месте, и новая уходила выше края — список у верха прокручивается к ней (C-0040, ERR-0055).
            val listState = rememberLazyListState()
            val topId = rows.first().id
            LaunchedEffect(topId) {
                if (listState.firstVisibleItemIndex <= 1) listState.scrollToItem(0)
            }
            LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs)) {
                items(rows, key = { row -> row.id }) { row ->
                    ChatRowItem(row = row, selected = row.id == selectedId, onClick = { onSelect(row.id) })
                }
            }
        }
    }
}

/** Результаты поиска: найденные чаты, затем «Сообщения»; ничего — «Ничего не найдено». */
@Composable
private fun SearchResults(
    rows: List<ChatListRow>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    found: List<FoundMessage>,
    onOpenFound: (FoundMessage) -> Unit,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    if (rows.isEmpty() && found.isEmpty()) {
        Text(DesktopStrings.searchEmpty, style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE), color = colors.textSecondary)
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
        items(rows, key = { row -> "chat:" + row.id }) { row ->
            ChatRowItem(row = row, selected = row.id == selectedId, onClick = { onSelect(row.id) })
        }
        if (found.isNotEmpty()) {
            item(key = "messages") {
                Text(
                    text = DesktopStrings.searchMessages,
                    style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = InlySpacing.s),
                )
            }
            items(found, key = { item -> "msg:" + item.id }) { item -> FoundItem(item) { onOpenFound(item) } }
        }
    }
}

/** Строка найденного сообщения: имя, ниже фрагмент в две строки. */
@Composable
private fun FoundItem(item: FoundMessage, onClick: () -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(InlyRadius.capture)).clickable(onClick = onClick)
            .padding(horizontal = InlySpacing.s, vertical = InlySpacing.xs),
    ) {
        Text(item.title, style = InlyDesktop.typography.style(InlyTextStyle.BODY), color = colors.textPrimary, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        Text(item.snippet, style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE), color = colors.textSecondary,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Пункт меню «+»: иконка кита и подпись. */
@Composable
private fun PaneMenuItem(icon: DesktopIcon, label: String, onClick: () -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    DropdownMenuItem(
        text = { Text(label, style = InlyDesktop.typography.style(InlyTextStyle.BODY), color = colors.textPrimary) },
        leadingIcon = { DesktopIconImage(icon = icon, tint = colors.accent) },
        onClick = onClick,
    )
}

/** Поиск как в ките (InlySearchField): серая заливка, лупа, крестик очистки; без рамки. */
@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Row(
        modifier = Modifier.fillMaxWidth().height(InlySize.buttonCompact)
            .background(colors.controlFill, InlyRadius.captureShape)
            .padding(horizontal = InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
    ) {
        DesktopIconImage(icon = DesktopIcon.SEARCH, tint = colors.textSecondary, size = InlySize.iconSmall + InlySpacing.xxs)
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = DesktopStrings.search,
                    style = InlyDesktop.typography.style(InlyTextStyle.SUBHEADLINE),
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = InlyDesktop.typography.style(InlyTextStyle.SUBHEADLINE).copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = DesktopStrings.searchPrompt },
            )
        }
        if (query.isNotEmpty()) {
            DesktopIconImage(
                icon = DesktopIcon.CLOSE,
                tint = colors.textSecondary,
                size = InlySize.iconSmall,
                description = DesktopStrings.close,
                modifier = Modifier.clip(InlyRadius.circle).clickable { onQuery("") },
            )
        }
    }
}

/**
 * Полоса над списком чатов (стиль полосы «Нет сети» из DesktopApp): десктоп принимает историю с телефона —
 * «Загружаем историю…», а если не вышло — «История с телефона не загрузилась» и «Повторить».
 */
@Composable
private fun HistoryStrip(state: HistoryTransferState, onRetry: () -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Перенос не удался: полоса красная и предлагает повтор.
    val failed = state == HistoryTransferState.FAILED
    Row(
        modifier = Modifier.fillMaxWidth()
            .background((if (failed) colors.error else colors.accent).copy(alpha = InlyOpacity.bannerFill))
            .padding(horizontal = InlySpacing.m, vertical = InlySpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
    ) {
        Text(
            text = if (failed) DesktopStrings.historyFailed else DesktopStrings.historyLoading,
            style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
            color = if (failed) colors.error else colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        if (failed) {
            TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = InlySize.buttonCompact)) {
                Text(
                    text = DesktopStrings.retry,
                    style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                    color = colors.accent,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Строка контакта: аватарка, имя и время, последнее сообщение и бейдж непрочитанных; выбранная — подсвечена. */
@Composable
private fun ChatRowItem(row: ChatListRow, selected: Boolean, onClick: () -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Выбранная — заливка акцента, остальные — подсветка при наведении.
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val background = when {
        selected -> colors.accent.copy(alpha = InlyOpacity.chipFill)
        hovered -> colors.controlFill
        else -> Color.Transparent
    }
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(InlyRadius.captureShape)
            .background(background)
            .hoverable(hover)
            .clickable(onClick = onClick)
            .heightIn(min = InlySize.contactRow + InlySpacing.s)
            .padding(horizontal = InlySpacing.s, vertical = InlySpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
    ) {
        DesktopAvatar(name = row.title, photo = row.photo, size = InlySize.avatarRow)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs)) {
                Text(
                    text = row.title,
                    style = InlyDesktop.typography.style(InlyTextStyle.BODY_EMPHASIZED),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (row.time.isNotEmpty()) {
                    Text(
                        text = row.time,
                        style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                        color = if (row.unread > 0) colors.accent else colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs)) {
                val previewModifier = Modifier.weight(1f)
                if (row.draft.isNotBlank()) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = colors.accent)) { append(DesktopStrings.draftPrefix) }
                            append(" ")
                            append(row.draft.replace('\n', ' '))
                        },
                        style = InlyDesktop.typography.style(InlyTextStyle.SUBHEADLINE),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = previewModifier,
                    )
                } else {
                    Text(
                        text = row.preview,
                        style = InlyDesktop.typography.style(InlyTextStyle.SUBHEADLINE),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = previewModifier,
                    )
                }
                if (row.unread > 0) UnreadBadge(row.unread)
            }
        }
    }
}

/** Бейдж непрочитанных, как InlyUnreadBadge кита: капсула акцента, число, 99+ при большом. */
@Composable
private fun UnreadBadge(count: Int) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Box(
        modifier = Modifier.heightIn(min = InlySize.unreadBadge).widthIn(min = InlySize.unreadBadge)
            .background(colors.accent, InlyRadius.capsule)
            .padding(horizontal = InlySpacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > MAX_BADGE) "$MAX_BADGE+" else count.toString(),
            style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD),
            color = colors.onAccent,
            maxLines = 1,
        )
    }
}

/** Больше этого числа бейдж пишет «99+». */
private const val MAX_BADGE = 99
