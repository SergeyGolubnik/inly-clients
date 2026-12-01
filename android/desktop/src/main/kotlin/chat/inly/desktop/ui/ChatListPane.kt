/*
 * ChatListPane.kt
 * Inly · Десктоп · Чаты · Слева
 *
 * Что делает: левая панель окна десктопа: заголовок «Чаты», кнопки «Пригласить» и «Ввести код», список контактов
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
import androidx.compose.foundation.background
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
 */
@Immutable
data class ChatListRow(
    val id: String,
    val title: String,
    val preview: String = "",
    val unread: Int = 0,
    val photo: AvatarPhoto? = null,
    val draft: String = "",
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
    modifier: Modifier = Modifier,
) {
    // Палитра и шрифты кита.
    val colors = InlyDesktop.colors
    Column(
        modifier = modifier.width(ListPaneWidth).fillMaxHeight().background(colors.screenBackground)
            .padding(horizontal = InlySpacing.m, vertical = InlySpacing.l),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.m),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = DesktopStrings.chats,
                style = InlyDesktop.typography.style(InlyTextStyle.HEADLINE),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onSettings,
                modifier = Modifier.heightIn(min = InlySize.buttonCompact),
            ) {
                Text(
                    text = DesktopStrings.settings,
                    style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                    color = colors.accent,
                    maxLines = 1,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.s), modifier = Modifier.fillMaxWidth()) {
            PaneButton(DesktopStrings.invite, onInvite, Modifier.weight(1f))
            PaneButton(DesktopStrings.enterCode, onCode, Modifier.weight(1f))
        }
        PaneButton(DesktopStrings.callByLink, onCallByLink, Modifier.fillMaxWidth())
        HorizontalDivider(thickness = InlySize.hairline, color = colors.surfaceCardStroke)
        // Перенос истории с телефона (C-0042): полоса только пока идёт приём или когда он не удался.
        if (historyTransfer == HistoryTransferState.RECEIVING || historyTransfer == HistoryTransferState.FAILED) {
            HistoryStrip(state = historyTransfer, onRetry = onRetryHistory)
        }
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text(DesktopStrings.searchPrompt, style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE)) },
            singleLine = true,
            textStyle = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
            modifier = Modifier.fillMaxWidth(),
        )
        if (query.isNotBlank()) {
            SearchResults(rows = rows, selectedId = selectedId, onSelect = onSelect, found = found, onOpenFound = onOpenFound)
        } else if (rows.isEmpty()) {
            Text(
                text = DesktopStrings.emptyChats,
                style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                color = colors.textSecondary,
            )
        } else {
            // Новая строка сверху (контакт добавили на телефоне, свежее сообщение): ключи держат прежний первый
            // элемент на месте, и новая уходила выше края — список у верха прокручивается к ней (C-0040, ERR-0055).
            val listState = rememberLazyListState()
            val topId = rows.first().id
            LaunchedEffect(topId) {
                if (listState.firstVisibleItemIndex <= 1) listState.scrollToItem(0)
            }
            LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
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

/** Кнопка панели: второстепенная, во всю половину ряда. */
@Composable
private fun PaneButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = InlySize.buttonCompact)) {
        Text(
            text = label,
            style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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

/** Строка контакта: аватарка, имя, последнее сообщение, число непрочитанных; выбранная — подсвечена. */
@Composable
private fun ChatRowItem(row: ChatListRow, selected: Boolean, onClick: () -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Фон строки: выбранная — заливка акцента, как выделение в ките.
    val background = if (selected) colors.accent.copy(alpha = InlyOpacity.chipFill) else colors.screenBackground
    Column(
        modifier = Modifier.fillMaxWidth()
            .background(background, RoundedCornerShape(InlyRadius.capture))
            .clickable(onClick = onClick)
            .heightIn(min = InlySize.contactRow)
            .padding(horizontal = InlySpacing.m, vertical = InlySpacing.s),
    ) {
        // Аватарка слева, текст — справа: имя и превью стоят против середины круга, как в строке кита.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        ) {
            DesktopAvatar(name = row.title, photo = row.photo, size = InlySize.avatarRow)
            Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row.title,
                        style = InlyDesktop.typography.style(InlyTextStyle.BODY_EMPHASIZED),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (row.unread > 0) {
                        Text(
                            text = row.unread.toString(),
                            style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD),
                            color = colors.accent,
                        )
                    }
                }
                if (row.draft.isNotBlank()) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = colors.accent)) { append(DesktopStrings.draftPrefix) }
                            append(" ")
                            append(row.draft.replace('\n', ' '))
                        },
                        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (row.preview.isNotEmpty()) {
                    Text(
                        text = row.preview,
                        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
