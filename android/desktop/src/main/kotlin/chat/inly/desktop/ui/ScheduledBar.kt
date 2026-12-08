/*
 * ScheduledBar.kt
 * Inly · Десктоп · Чаты · Отложенные
 *
 * Что делает: плашка «Запланировано: N» над полем ввода чата десктопа; щелчок открывает меню со своими отложенными
 * (начало текста, «Отправится 9 дек., 21:00») и двумя действиями у строки — «Отправить сейчас» и «Удалить».
 * Зачем: отложенные сообщения (C-0069, ADR-076 п.9): десктоп видит и отправляет/удаляет отложенное, а ставит его —
 * телефон (как таймер исчезающих, ADR-075). В ленте отложенных нет — они здесь.
 * Связи: ChatPane (ставит над полем ввода), AppState.sendScheduledNow / deleteScheduled; образец — Android
 * ChatScheduledBar и ChatScheduledSheet.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.messages.ChatMessage

/** Ширина меню отложенных. */
private val MENU_WIDTH = 420.dp

/** Сколько символов текста отложенного в строке меню. */
private const val SNIPPET_CHARS = 120

/**
 * Плашка отложенных [scheduled] (по возрастанию времени отправки). [onSendNow] — отправить сразу,
 * [onDelete] — удалить до отправки (собеседник ничего не узнает).
 */
@Composable
internal fun ScheduledBar(
    scheduled: List<ChatMessage>,
    onSendNow: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    if (scheduled.isEmpty()) return
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Открыто меню отложенных.
    var menuOpen by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceCard)
                .clickable { menuOpen = true }
                .padding(horizontal = InlySpacing.l, vertical = InlySpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "⏰ " + DesktopStrings.scheduledBar(scheduled.size),
                style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE_EMPHASIZED),
                color = colors.accent,
                maxLines = 1,
            )
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            modifier = Modifier.widthIn(min = MENU_WIDTH, max = MENU_WIDTH),
        ) {
            scheduled.forEach { message ->
                ScheduledMenuRow(
                    message = message,
                    onSendNow = {
                        menuOpen = false
                        onSendNow(message.id)
                    },
                    onDelete = {
                        menuOpen = false
                        onDelete(message.id)
                    },
                )
            }
        }
    }
}

/** Строка меню: начало текста, время отправки и два действия. */
@Composable
private fun ScheduledMenuRow(message: ChatMessage, onSendNow: () -> Unit, onDelete: () -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    DropdownMenuItem(
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs)) {
                    Text(
                        text = snippet(message),
                        style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    message.deliverAt?.let { at ->
                        Text(
                            text = DesktopStrings.scheduledAt(TimeLabels.dateTime(at)),
                            style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                            color = colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
                RowButton(DesktopStrings.scheduledSendNow, colors.accent, onSendNow)
                RowButton(DesktopStrings.scheduledDelete, colors.error, onDelete)
            }
        },
        onClick = {},
    )
}

/** Текстовая кнопка строки меню. */
@Composable
private fun RowButton(label: String, color: Color, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = InlySize.buttonCompact)) {
        Text(text = label, style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE), color = color, maxLines = 1)
    }
}

/** Начало текста отложенного; у вложения без подписи — имя файла или «Вложение». */
private fun snippet(message: ChatMessage): String =
    message.displayText?.takeIf { it.isNotBlank() }?.replace('\n', ' ')?.take(SNIPPET_CHARS)
        ?: message.attachment?.name?.takeIf { it.isNotBlank() }
        ?: DesktopStrings.attachment

/** Отложенные из сообщений чата [messages]: по возрастанию времени отправки (C-0069). */
internal fun scheduledOf(messages: List<ChatMessage>): List<ChatMessage> =
    messages.filter { it.isScheduled }.sortedWith(compareBy({ it.deliverAt }, { it.id }))
