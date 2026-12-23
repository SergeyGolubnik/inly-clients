/*
 * FavoritesPane.kt
 * Inly Android · Десктоп · Простой режим
 *
 * Что делает: показывает крупные карточки чатов и выбор избранного на компьютере.
 * Зачем: близкий человек остаётся на привычном месте при новых сообщениях.
 * Связи: ChatListPane, SettingsDialog, ChatPane, DesktopAppState.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.desktop.InlyActionMenu
import chat.inly.messenger.designsystem.desktop.InlyCheckmark
import chat.inly.messenger.designsystem.desktop.InlyLabel
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.services.groups.GroupEntry

/** Проверяем актуальные связи. В группе из одного человека остаются доступными покупки. */
internal fun simpleChoices(
    rows: List<ChatListRow>,
    contacts: List<Contact>,
    groups: List<GroupEntry>,
    archived: Set<String>,
): List<ChatListRow> {
    // Имя и фото в файле настроек не дублируем.
    val allowed = contacts.filterNot { it.blocked || it.deleted }.mapTo(mutableSetOf()) { it.id }
    groups.filterNot { it.group.isChannel }.mapTo(allowed) { it.group.chatKey }
    return rows.filter { it.id in allowed && it.id !in archived }
}

/** Строка переключателя целиком доступна мышью и с клавиатуры. */
@Composable
internal fun SimpleModeToggle(enabled: Boolean, onChange: (Boolean) -> Unit) {
    // Подпись и отметка образуют одно действие.
    val colors = InlyDesktop.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = InlySize.buttonHero)
            .toggleable(value = enabled, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(InlySpacing.xs)) {
            InlyLabel(DesktopStrings.simpleMode, colors.textPrimary, style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE))
            InlyLabel(DesktopStrings.simpleHint, colors.textSecondary)
        }
        InlyCheckmark(enabled)
    }
}

/** Отдельное нажатие для выбора карточек. Редактирование никогда не открывает чат. */
@Composable
internal fun FavoritesPane(
    choices: List<ChatListRow>,
    favorites: List<String>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onFavorite: (String, Boolean) -> Unit,
    onShowAll: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    history: @Composable () -> Unit = {},
) {
    // Режим выбора и порядок показа независимы от поиска и времени последнего сообщения.
    var editing by remember { mutableStateOf(false) }
    val shown = remember(choices, favorites, editing) {
        if (editing) choices.sortedBy { it.title } else favorites.mapNotNull(choices.associateBy { it.id }::get)
    }
    val colors = InlyDesktop.colors
    Column(
        modifier.fillMaxHeight().background(colors.screenBackground).padding(InlySpacing.m),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InlyLabel(
                DesktopStrings.favorites, colors.textPrimary, Modifier.weight(1f).semantics { heading() },
                style = InlyDesktop.typography.style(InlyTextStyle.SCREEN_TITLE),
            )
            DesktopIconButton(DesktopIcon.SETTINGS, DesktopStrings.settings, onSettings, colors.accent)
        }
        history()
        key(editing) {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
                if (shown.isEmpty()) {
                    item {
                        InlyLabel(if (choices.isEmpty()) DesktopStrings.emptyChats else DesktopStrings.simpleHint, colors.textSecondary)
                    }
                }
                items(shown, key = { it.id }) { row ->
                    FavoriteCard(row, editing, row.id in favorites, row.id == selectedId, onSelect, onFavorite)
                }
            }
        }
        if (editing) {
            SimpleAction(DesktopStrings.done, DesktopIcon.SENT, Modifier.fillMaxWidth(), primary = true) { editing = false }
        } else {
            if (choices.isNotEmpty()) {
                SimpleAction(DesktopStrings.chooseFavorites, DesktopIcon.STAR, Modifier.fillMaxWidth(), primary = shown.isEmpty()) {
                    editing = true
                }
            }
            SimpleAction(DesktopStrings.allChats, DesktopIcon.CHAT, Modifier.fillMaxWidth(), primary = choices.isEmpty(), onClick = onShowAll)
        }
    }
}

/** Выбор объявляется как флажок, открытие чата как кнопка с именем. */
@Composable
private fun FavoriteCard(
    row: ChatListRow,
    editing: Boolean,
    favorite: Boolean,
    active: Boolean,
    onSelect: (String) -> Unit,
    onFavorite: (String, Boolean) -> Unit,
) {
    // Активный чат отмечен рамкой и семантикой выбора.
    val colors = InlyDesktop.colors
    val highlighted = if (editing) favorite else active
    val action = if (editing) {
        Modifier.toggleable(value = favorite, role = Role.Checkbox) { onFavorite(row.id, it) }
    } else {
        Modifier.semantics { selected = active }
            .clickable(role = Role.Button, onClickLabel = DesktopStrings.openChat) { onSelect(row.id) }
    }
    Row(
        Modifier.fillMaxWidth().clip(InlyRadius.cardShape).background(colors.surfaceCard)
            .border(
                if (highlighted) InlySize.selectionStroke else InlySize.hairline,
                if (highlighted) colors.accent else colors.surfaceCardStroke,
                InlyRadius.cardShape,
            ).then(action).padding(InlySpacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        DesktopAvatar(row.title, row.photo, InlySize.contactRow)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
            InlyLabel(row.title, colors.textPrimary, style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE))
            if (row.isGroup) InlyLabel(DesktopStrings.group, colors.textSecondary)
            if (row.unread > 0) InlyLabel(DesktopStrings.unread(row.unread), colors.accent)
        }
        if (editing) InlyCheckmark(favorite)
    }
}

/** Действия в открытом чате переносятся на новый ряд при увеличении шрифта. */
@Composable
internal fun SimpleChatActions(
    arrivalKey: String?,
    onArrival: (String, String) -> Unit,
    shoppingKey: String?,
    onCalendar: () -> Unit = {},
    onAlbums: () -> Unit = {},
    onShopping: () -> Unit,
) {
    if (arrivalKey == null && shoppingKey == null) return
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = InlySpacing.m, vertical = InlySpacing.s),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        if (arrivalKey != null) ArrivalMenu(arrivalKey, onArrival, simple = true)
        if (shoppingKey != null) {
            SimpleAction(DesktopStrings.shopping, DesktopIcon.SHOPPING, onClick = onShopping)
            SimpleAction(DesktopStrings.calendarTitle, DesktopIcon.CALENDAR, onClick = onCalendar)
            SimpleAction(DesktopStrings.albumsTitle, DesktopIcon.ALBUM, onClick = onAlbums)
        }
    }
}

/** Выход из группы не должен стоять рядом с повседневными действиями. Остаётся штатный вопрос подтверждения. */
@Composable
internal fun SimpleGroupMenu(onLeave: () -> Unit) {
    // Меню не переезжает в другую группу.
    var open by remember { mutableStateOf(false) }
    Box {
        DesktopIconButton(DesktopIcon.MORE, DesktopStrings.groupOptions, { open = true }, InlyDesktop.colors.accent)
        InlyActionMenu(open, listOf(DesktopStrings.leaveGroup), onDismiss = { open = false }) {
            open = false
            onLeave()
        }
    }
}

/** Большая кнопка без ограничения высоты и числа строк. */
@Composable
internal fun SimpleAction(
    text: String,
    icon: DesktopIcon,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    // Высококонтрастные пары из обеих тем кита.
    val colors = InlyDesktop.colors
    val ink = if (primary) colors.onAccent else colors.accent
    Row(
        modifier.heightIn(min = InlySize.buttonHero).clip(InlyRadius.bannerShape)
            .background(if (primary) colors.accent else colors.controlFill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = InlySpacing.m, vertical = InlySpacing.s),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DesktopIconImage(icon, ink, InlySize.iconLarge)
        InlyLabel(text, ink, style = InlyDesktop.typography.style(InlyTextStyle.HEADLINE))
    }
}
