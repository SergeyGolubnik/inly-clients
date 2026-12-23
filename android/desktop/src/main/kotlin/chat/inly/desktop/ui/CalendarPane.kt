/*
 * CalendarPane.kt
 * Inly Android · Десктоп · Чат
 *
 * Что делает: показывает календарь в панели группы: предстоящие и прошедшие события, форму и подтверждение удаления.
 * Зачем: дома удобно внести дни рождения с клавиатуры, не меняя черновик чата.
 * Связи: ChatPane, DesktopCalendar, CalendarForm, GroupCalendar, DesktopStrings (C-0115).
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.desktop.InlyLabel
import chat.inly.messenger.designsystem.desktop.InlyQuietAction
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.calendar.CalendarEvent
import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.calendar.EventDraft
import chat.inly.messenger.models.calendar.GroupCalendar
import chat.inly.messenger.models.calendar.SavedEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay

/** Как часто панель сверяет день и пояс компьютера, мс. */
private const val CLOCK_MILLIS = 60_000L

/** Календарь группы. [reminders] — выбор на этом компьютере по id события, [canShare] — есть новичок без событий. */
@Composable
internal fun CalendarPane(
    calendar: GroupCalendar,
    reminders: Map<String, CalendarReminder>,
    onSave: (SavedEvent, CalendarReminder?) -> Unit,
    onRemove: (CalendarEvent) -> Unit,
    onRetry: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    canShare: Boolean = false,
    onShare: () -> Unit = {},
    disappearing: Boolean = false,
    zone: ZoneId? = null,
    now: Long? = null,
    editing: EventDraft? = null,
) {
    // Окно живёт неделями: день и пояс перечитываем.
    var clock by remember { mutableStateOf(now ?: Instant.now().epochSecond) }
    LaunchedEffect(now) {
        while (now == null) {
            delay(CLOCK_MILLIS)
            clock = Instant.now().epochSecond
        }
    }
    // Пояс и день для подписей.
    val here = zone ?: ZoneId.systemDefault()
    val today = Instant.ofEpochSecond(clock).atZone(here).toLocalDate()
    // Форма исчезнувшего события закрывается: его удалили на другом устройстве.
    var draft by remember { mutableStateOf(editing) }
    val current = calendar.events.find { it.id == draft?.source?.id }
    val form = draft?.takeIf { it.source == null || current != null }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.widthIn(max = InlySize.readableWidth).fillMaxWidth().padding(InlySpacing.l),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
        ) {
            CalendarHeader(form, onDismiss)
            if (form != null) {
                CalendarForm(
                    initial = form,
                    current = current,
                    reminder = form.source?.let { reminders[it.id] },
                    onSave = { saved, reminder ->
                        draft = null
                        onSave(saved, reminder)
                    },
                    onCancel = { draft = null },
                )
            } else {
                CalendarNotices(calendar, disappearing, canShare, onShare, onRetry)
                InlyQuietAction(onClick = { draft = EventDraft.new(false, Instant.now().epochSecond, here) }) {
                    InlyLabel(DesktopStrings.calendarAdd, color = InlyDesktop.colors.accent)
                }
                CalendarEvents(calendar, reminders, here, today, onRemove) { draft = EventDraft.of(it, clock, here) }
            }
        }
    }
}

/** Заголовок списка или формы и закрытие панели. */
@Composable
private fun CalendarHeader(form: EventDraft?, onDismiss: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        InlyLabel(
            when {
                form == null -> DesktopStrings.calendarTitle
                form.source == null -> DesktopStrings.calendarAdd
                else -> DesktopStrings.calendarEdit
            },
            modifier = Modifier.weight(1f),
            color = InlyDesktop.colors.textPrimary,
            style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE),
        )
        DesktopIconButton(DesktopIcon.CLOSE, DesktopStrings.close, onDismiss, InlyDesktop.colors.textSecondary)
    }
}

/** Таймер чата, очередь отправки и новые участники. */
@Composable
private fun CalendarNotices(
    calendar: GroupCalendar,
    disappearing: Boolean,
    canShare: Boolean,
    onShare: () -> Unit,
    onRetry: (List<String>) -> Unit,
) {
    // Палитра текущей темы.
    val colors = InlyDesktop.colors
    if (disappearing) InlyLabel(DesktopStrings.calendarTimer, color = colors.textSecondary)
    if (calendar.pending) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InlyLabel(DesktopStrings.shoppingPending, color = colors.textSecondary)
            if (calendar.failedIds.isNotEmpty()) {
                InlyQuietAction(onClick = { onRetry(calendar.failedIds) }) { InlyLabel(DesktopStrings.retry, color = colors.accent) }
            }
        }
    }
    if (canShare) {
        InlyLabel(DesktopStrings.calendarShareHint, color = colors.textSecondary)
        InlyQuietAction(onClick = onShare) { InlyLabel(DesktopStrings.calendarShare, color = colors.accent) }
    }
    if (calendar.events.isEmpty()) InlyLabel(DesktopStrings.calendarEmpty, color = colors.textSecondary)
}

/** Два раздела событий. */
@Composable
private fun CalendarEvents(
    calendar: GroupCalendar,
    reminders: Map<String, CalendarReminder>,
    zone: ZoneId,
    today: LocalDate,
    onRemove: (CalendarEvent) -> Unit,
    onEdit: (CalendarEvent) -> Unit,
) {
    // Событие, ожидающее подтверждения удаления.
    var removing by remember { mutableStateOf<String?>(null) }
    // Пустые разделы скрываем.
    val sections = listOf(
        DesktopStrings.calendarUpcoming to calendar.upcoming(zone, today),
        DesktopStrings.calendarPast to calendar.past(zone, today),
    ).filter { it.second.isNotEmpty() }
    LazyColumn {
        for ((title, events) in sections) {
            item(key = title) {
                InlyLabel(
                    title,
                    color = InlyDesktop.colors.textSecondary,
                    style = InlyDesktop.typography.style(InlyTextStyle.SUBHEADLINE),
                    modifier = Modifier.padding(vertical = InlySpacing.s),
                )
            }
            items(events, key = { it.id }) { event ->
                EventRow(
                    event = event,
                    details = CalendarLabels.details(event, zone, today),
                    reminds = event.id in reminders,
                    confirming = removing == event.id,
                    onEdit = { onEdit(event) },
                    onAsk = { removing = if (it) event.id else null },
                    onRemove = {
                        removing = null
                        onRemove(event)
                    },
                )
            }
        }
    }
}

/** Событие: нажатие открывает правку, удаление подтверждается на месте. */
@Composable
private fun EventRow(
    event: CalendarEvent,
    details: String,
    reminds: Boolean,
    confirming: Boolean,
    onEdit: () -> Unit,
    onAsk: (Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    // Палитра текущей темы.
    val colors = InlyDesktop.colors
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.weight(1f)
                    .clickable(onClickLabel = DesktopStrings.calendarEdit, role = Role.Button, onClick = onEdit)
                    .padding(vertical = InlySpacing.xs),
            ) {
                InlyLabel(event.title, color = colors.textPrimary)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InlyLabel(
                        details,
                        color = colors.textSecondary,
                        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                    )
                    if (reminds) {
                        DesktopIconImage(
                            icon = DesktopIcon.REMINDER,
                            tint = colors.textSecondary,
                            size = InlySpacing.l,
                            description = DesktopStrings.calendarPrivate,
                        )
                    }
                }
            }
            InlyQuietAction(onClick = { onAsk(true) }) { InlyLabel(DesktopStrings.shoppingRemove, color = colors.error) }
        }
        if (confirming) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InlyLabel(DesktopStrings.shoppingConfirm, color = colors.textPrimary, modifier = Modifier.weight(1f))
                InlyQuietAction(onClick = { onAsk(false) }) { InlyLabel(DesktopStrings.cancel, color = colors.textSecondary) }
                InlyQuietAction(onClick = onRemove) { InlyLabel(DesktopStrings.shoppingRemove, color = colors.error) }
            }
        }
    }
}
