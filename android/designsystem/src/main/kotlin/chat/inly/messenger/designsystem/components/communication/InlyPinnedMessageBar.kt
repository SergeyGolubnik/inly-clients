/*
 * InlyPinnedMessageBar.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: плашка закреплённых сообщений под шапкой чата: слева полоски позиции (как в Telegram), заголовок
 * и начало текста текущего закрепа; справа крестик «Открепить» (закреп один) или «Все закреплённые» (их несколько).
 * Касание плашки ведёт к сообщению.
 * Зачем: закрепов у пары несколько (C-0056, ADR-061); плашка закрашена карточкой поверх фона, чтобы лента под ней
 * не просвечивала (приёмка 16.10, ERR-0232 iOS).
 * Связи: InlyIconButton; рисует экран чата Android и десктоп. Аналог на iOS — InlyPinnedMessageBar.swift.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButtonStyle
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Сколько полосок видно сразу; при большем числе закрепов окно полосок едет за текущим (как в Telegram). */
private const val VISIBLE_BARS = 4

/** Прозрачность полосок не текущих закрепов. */
private const val IDLE_BAR_ALPHA = 0.3f

/** Высота столбика полосок. */
private val BARS_HEIGHT = 34.dp

/** Ширина полоски. */
private val BAR_WIDTH = 2.dp

/** Зазор между полосками. */
private val BAR_GAP = 2.dp

/**
 * Плашка закреплённых. [count] — сколько закреплено, [position] — номер текущего (0 — самое новое),
 * [onClick] — к текущему сообщению; закреп один — [onUnpin] (крестик [unpinLabel]), несколько — [onShowAll]
 * (кнопка [allLabel]).
 */
@Composable
public fun InlyPinnedMessageBar(
    title: String,
    text: String,
    unpinLabel: String,
    onClick: () -> Unit,
    onUnpin: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int = 1,
    position: Int = 0,
    allLabel: String = unpinLabel,
    onShowAll: () -> Unit = onUnpin,
) {
    // Палитра темы.
    val colors = InlyTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceCard)
            .padding(horizontal = InlySpacing.m, vertical = InlySpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).clickable(role = Role.Button, onClick = onClick),
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PinBars(count = count, position = position)
            Column {
                InlyText(text = title, style = InlyTheme.typography.captionBold, color = colors.accent, maxLines = 1)
                InlyText(text = text, style = InlyTheme.typography.footnote, maxLines = 1)
            }
        }
        if (count > 1) {
            InlyIconButton(InlyIcon.LIST, allLabel, onShowAll, style = InlyIconButtonStyle.MUTED)
        } else {
            InlyIconButton(InlyIcon.CLOSE, unpinLabel, onUnpin, style = InlyIconButtonStyle.MUTED)
        }
    }
}

/**
 * Полоски позиции: снизу самое новое, выше — старее; текущая закрашена акцентом. Видно до [VISIBLE_BARS] полосок,
 * окно сдвигается так, чтобы текущая была внутри.
 */
@Composable
private fun PinBars(count: Int, position: Int) {
    // Акцент темы.
    val accent = InlyTheme.colors.accent
    // Сколько полосок рисовать и с какого закрепа начинается окно.
    val shown = count.coerceIn(1, VISIBLE_BARS)
    val current = position.coerceIn(0, count.coerceAtLeast(1) - 1)
    val first = (current - shown + 1).coerceAtLeast(0).coerceAtMost(count.coerceAtLeast(1) - shown)
    // Высота одной полоски.
    val barHeight = (BARS_HEIGHT - BAR_GAP * (shown - 1)) / shown
    Box(modifier = Modifier.height(BARS_HEIGHT), contentAlignment = Alignment.Center) {
        Column(verticalArrangement = Arrangement.spacedBy(BAR_GAP)) {
            // Сверху — старее: идём от последнего закрепа окна к первому.
            for (index in (first + shown - 1) downTo first) {
                Box(
                    modifier = Modifier
                        .width(BAR_WIDTH)
                        .height(barHeight)
                        .clip(RoundedCornerShape(BAR_WIDTH))
                        .background(if (index == current) accent else accent.copy(alpha = IDLE_BAR_ALPHA)),
                )
            }
        }
    }
}

@InlyPreviews
@Composable
private fun InlyPinnedMessageBarPreview() {
    InlyPreviewSurface {
        Column {
            InlyPinnedMessageBar("Pinned message", "Meet at the station at 8", "Unpin", onClick = {}, onUnpin = {})
            InlyPinnedMessageBar(
                title = "Pinned message 2 of 5",
                text = "Tickets are in the shared folder",
                unpinLabel = "Unpin",
                onClick = {},
                onUnpin = {},
                count = 5,
                position = 1,
                allLabel = "All pinned",
            )
        }
    }
}
