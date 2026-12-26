/*
 * PinnedBar.kt
 * Inly · Десктоп · Чаты · Закреплённые
 *
 * Что делает: плашка закреплённых сообщений под шапкой чата десктопа: слева полоски позиции, заголовок
 * («Закреплённое 2 из 5») и начало текста текущего закрепа. Щелчок — к сообщению в ленте и к следующему
 * (более старому, по кругу), как в Telegram. Справа: закреп один — «Открепить»; несколько — «Все закреплённые»:
 * меню со списком (щелчок — к сообщению, «Открепить» у строки) и «Открепить все».
 * Зачем: несколько закрепов у пары (C-0056, ADR-061), паритет с Android и iOS.
 * Связи: ChatPane (ставит под шапку, прокручивает ленту); образец — кит Android InlyPinnedMessageBar.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.messages.ChatMessage

/** Сколько полосок видно сразу; дальше окно полосок едет за текущим закрепом. */
private const val VISIBLE_BARS = 4

/** Прозрачность полосок не текущих закрепов. */
private const val IDLE_BAR_ALPHA = 0.3f

/** Высота столбика полосок. */
private val BARS_HEIGHT = 34.dp

/** Ширина полоски. */
private val BAR_WIDTH = 2.dp

/** Зазор между полосками. */
private val BAR_GAP = 2.dp

/** Ширина меню «Все закреплённые». */
private val MENU_WIDTH = 360.dp

/** Сколько символов закрепа в плашке и меню. */
private const val SNIPPET_CHARS = 120

/**
 * Плашка закреплённых [pinned] (самые новые первыми). [onShow] — прокрутить ленту к сообщению,
 * [onUnpin] — открепить одно, [onUnpinAll] — открепить все.
 */
@Composable
internal fun PinnedBar(
    pinned: List<ChatMessage>,
    onShow: (String) -> Unit,
    onUnpin: (String) -> Unit,
    onUnpinAll: () -> Unit,
) {
    if (pinned.isEmpty()) return
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Номер закрепа на плашке; список стал короче — номер внутри него.
    var index by remember { mutableIntStateOf(0) }
    val current = index.coerceIn(0, pinned.lastIndex)
    // Открыто меню «Все закреплённые».
    var menuOpen by remember { mutableStateOf(false) }
    // Текущий закреп.
    val item = pinned[current]
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceCard)
            .padding(horizontal = InlySpacing.l, vertical = InlySpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).clickable {
                onShow(item.id)
                index = (current + 1) % pinned.size
            },
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PinBars(count = pinned.size, position = current)
            Column {
                Text(
                    text = if (pinned.size > 1) DesktopStrings.pinnedPosition(current + 1, pinned.size) else DesktopStrings.pinnedTitle,
                    style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD),
                    color = colors.accent,
                    maxLines = 1,
                )
                Text(
                    text = snippet(item),
                    style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box {
            if (pinned.size > 1) {
                BarButton(DesktopStrings.pinnedAll) { menuOpen = true }
            } else {
                BarButton(DesktopStrings.unpin) { onUnpin(item.id) }
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                modifier = Modifier.widthIn(min = MENU_WIDTH, max = MENU_WIDTH),
            ) {
                pinned.forEachIndexed { position, message ->
                    PinnedMenuRow(
                        message = message,
                        onShow = {
                            menuOpen = false
                            onShow(message.id)
                            index = (position + 1) % pinned.size
                        },
                        onUnpin = { onUnpin(message.id) },
                    )
                }
                HorizontalDivider(thickness = InlySize.hairline, color = colors.surfaceCardStroke)
                DropdownMenuItem(
                    text = { Text(DesktopStrings.unpinAll, color = colors.error) },
                    onClick = {
                        menuOpen = false
                        onUnpinAll()
                    },
                )
            }
        }
    }
}

/** Строка меню: начало текста закрепа и «Открепить». */
@Composable
private fun PinnedMenuRow(message: ChatMessage, onShow: () -> Unit, onUnpin: () -> Unit) {
    DropdownMenuItem(
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = snippet(message),
                    style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                    color = InlyDesktop.colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                BarButton(DesktopStrings.unpin, onUnpin)
            }
        },
        onClick = onShow,
    )
}

/** Текстовая кнопка плашки и меню. */
@Composable
private fun BarButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = InlySize.buttonCompact)) {
        Text(
            text = label,
            style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
            color = InlyDesktop.colors.accent,
            maxLines = 1,
        )
    }
}

/** Полоски позиции: снизу самое новое, выше — старее; текущая закрашена акцентом. */
@Composable
private fun PinBars(count: Int, position: Int) {
    // Акцент кита.
    val accent = InlyDesktop.colors.accent
    // Сколько полосок рисовать и с какого закрепа начинается окно.
    val shown = count.coerceIn(1, VISIBLE_BARS)
    val first = (position - shown + 1).coerceAtLeast(0).coerceAtMost(count - shown)
    // Высота одной полоски.
    val barHeight = (BARS_HEIGHT - BAR_GAP * (shown - 1)) / shown
    Column(modifier = Modifier.height(BARS_HEIGHT), verticalArrangement = Arrangement.spacedBy(BAR_GAP)) {
        for (index in (first + shown - 1) downTo first) {
            Box(
                modifier = Modifier
                    .width(BAR_WIDTH)
                    .height(barHeight)
                    .clip(RoundedCornerShape(BAR_WIDTH))
                    .background(if (index == position) accent else accent.copy(alpha = IDLE_BAR_ALPHA)),
            )
        }
    }
}

/** Начало текста закрепа; у вложения без подписи — имя файла или «Вложение». */
private fun snippet(message: ChatMessage): String =
    message.displayText?.takeIf { it.isNotBlank() }?.replace('\n', ' ')?.take(SNIPPET_CHARS)
        ?: message.attachment?.takeIf { it.videoNote }?.let { DesktopStrings.videoNote }
        ?: message.attachment?.stickerEmoji?.let(DesktopStrings::stickerPreview)
        ?: message.attachment?.name?.takeIf { it.isNotBlank() }
        ?: DesktopStrings.attachment

/** Закреплённые из ленты [messages] по id [pinnedIds]: самые новые первыми, удалённые не показываются. */
internal fun pinnedOf(messages: List<ChatMessage>, pinnedIds: List<String>): List<ChatMessage> {
    if (pinnedIds.isEmpty()) return emptyList()
    // Закреплённые для быстрого поиска.
    val ids = pinnedIds.toSet()
    return messages.asReversed().filter { !it.deleted && (it.id in ids || it.clientId in ids) }
}
