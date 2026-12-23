/*
 * CalendarForm.kt
 * Inly Android · Десктоп · Чат
 *
 * Что делает: форма события или дня рождения с датой, набранной с клавиатуры, и напоминанием на этом компьютере.
 * Зачем: с клавиатуры несколько дат вносятся быстрее, чем выбором в календаре.
 * Связи: CalendarPane, EventDraft, CalendarLabels.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.desktop.InlyActionMenu
import chat.inly.messenger.designsystem.desktop.InlyCheckmark
import chat.inly.messenger.designsystem.desktop.InlyLabel
import chat.inly.messenger.designsystem.desktop.InlyLineInput
import chat.inly.messenger.designsystem.desktop.InlyQuietAction
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.models.calendar.CalendarChange
import chat.inly.messenger.models.calendar.CalendarEvent
import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.calendar.EventDraft
import chat.inly.messenger.models.calendar.SavedEvent
import java.time.format.TextStyle
import java.util.Locale

/** Форма [initial]. [current] — то же событие сейчас, [reminder] — сохранённый выбор этого компьютера. */
@Composable
internal fun CalendarForm(
    initial: EventDraft,
    current: CalendarEvent?,
    reminder: CalendarReminder?,
    onSave: (SavedEvent, CalendarReminder?) -> Unit,
    onCancel: () -> Unit,
) {
    // Палитра текущей темы.
    val colors = InlyDesktop.colors
    // Набранный текст хранится как есть, чтобы ошибку можно было исправить.
    var draft by remember { mutableStateOf(initial) }
    var date by remember { mutableStateOf(CalendarLabels.input(initial.start.toLocalDate())) }
    var time by remember { mutableStateOf(CalendarLabels.input(initial.start.toLocalTime())) }
    var birth by remember { mutableStateOf(initial.birthday?.let(CalendarLabels::input).orEmpty()) }
    var chosen by remember { mutableStateOf(reminder) }
    // Итог с разобранной датой; `null` — сохранять нечего.
    val saved = filled(draft, date, time, birth)?.save(current)
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        if (draft.source == null) KindRow(draft.isBirthday) { draft = draft.copy(isBirthday = it) }
        InlyLineInput(
            value = draft.title,
            onValueChange = { if (it.length <= CalendarChange.MAX_TITLE) draft = draft.copy(title = it) },
            hint = if (draft.isBirthday) DesktopStrings.calendarBirthdayHint else DesktopStrings.calendarEventHint,
            modifier = Modifier.fillMaxWidth(),
        )
        if (draft.isBirthday) {
            Field(DesktopStrings.calendarDate, birth, DesktopStrings.calendarBirthFormat) { birth = it }
            if (CalendarLabels.birthDate(birth)?.isLeapDay == true) {
                InlyLabel(DesktopStrings.calendarLeap, color = colors.textSecondary)
            }
        } else {
            Field(DesktopStrings.calendarDate, date, DesktopStrings.calendarDateFormat) { date = it }
            Field(DesktopStrings.calendarTime, time, DesktopStrings.calendarTimeFormat) { time = it }
            InlyLabel(
                DesktopStrings.calendarZone(draft.zone.getDisplayName(TextStyle.FULL, Locale.getDefault())),
                color = colors.textSecondary,
            )
        }
        ReminderRow(draft.isBirthday, chosen) { chosen = it }
        Row {
            // Поменялось событие или только напоминание.
            val ready = saved != null && (saved.change != null || chosen != reminder)
            InlyQuietAction(onClick = { saved?.let { onSave(it, chosen) } }, enabled = ready) {
                InlyLabel(DesktopStrings.save, color = if (ready) colors.accent else colors.textSecondary)
            }
            InlyQuietAction(onClick = onCancel) { InlyLabel(DesktopStrings.cancel, color = colors.textSecondary) }
        }
    }
}

/** Черновик с набранными датой и временем; `null` — их не разобрать. Нетронутое время сохраняет секунды. */
internal fun filled(draft: EventDraft, date: String, time: String, birth: String): EventDraft? {
    if (draft.isBirthday) return CalendarLabels.birthDate(birth)?.let { draft.copy(birthday = it) }
    // Набранные дата и время.
    val day = CalendarLabels.date(date) ?: return null
    val typed = CalendarLabels.time(time) ?: return null
    // В поле видны только часы и минуты.
    val before = draft.start.toLocalTime()
    val same = typed.hour == before.hour && typed.minute == before.minute
    return draft.copy(start = day.atTime(if (same) before else typed))
}

/** Вид события выбирается только у нового. */
@Composable
private fun KindRow(isBirthday: Boolean, onChange: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.l)) {
        for (option in listOf(false, true)) {
            Row(
                Modifier.selectable(option == isBirthday, role = Role.RadioButton) { onChange(option) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
            ) {
                InlyCheckmark(option == isBirthday)
                InlyLabel(
                    if (option) DesktopStrings.calendarBirthday else DesktopStrings.calendarEvent,
                    color = InlyDesktop.colors.textPrimary,
                )
            }
        }
    }
}

/** Подпись и поле с форматом ввода. */
@Composable
private fun Field(title: String, value: String, format: String, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
        InlyLabel("$title · $format", color = InlyDesktop.colors.textSecondary)
        InlyLineInput(value = value, onValueChange = onChange, hint = format, modifier = Modifier.fillMaxWidth())
    }
}

/** Напоминание на этом компьютере. Час до дня рождения не предлагаем. */
@Composable
private fun ReminderRow(isBirthday: Boolean, chosen: CalendarReminder?, onChoose: (CalendarReminder?) -> Unit) {
    // Меню вариантов.
    var open by remember { mutableStateOf(false) }
    val options = listOf(null) + CalendarReminder.entries.filter { !isBirthday || it != CalendarReminder.HOUR }
    Column {
        InlyLabel(DesktopStrings.calendarReminder, color = InlyDesktop.colors.textSecondary)
        Box {
            InlyQuietAction(onClick = { open = true }) {
                InlyLabel(CalendarLabels.reminder(chosen, isBirthday), color = InlyDesktop.colors.accent)
            }
            InlyActionMenu(open, options.map { CalendarLabels.reminder(it, isBirthday) }, onDismiss = { open = false }) {
                open = false
                onChoose(options[it])
            }
        }
        if (chosen != null) InlyLabel(DesktopStrings.calendarReminderHint, color = InlyDesktop.colors.textSecondary)
    }
}
