/*
 * ChatCalendarForm.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: форма события и дня рождения с датой, временем и напоминанием на этом телефоне.
 * Зачем: день рождения хранится датой без пояса, а обычное событие моментом, поэтому поля у них разные.
 * Связи: ChatCalendarSheet, EventDraft, системные диалоги даты и времени, InlyPickerRow.
 */

package chat.inly.messenger.features.communication.chat.views

import android.Manifest
import android.app.DatePickerDialog
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.components.controls.InlyPickerRow
import chat.inly.messenger.designsystem.components.controls.InlySegmentedPicker
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.controls.InlyTextField
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.models.calendar.BirthDate
import chat.inly.messenger.models.calendar.CalendarChange
import chat.inly.messenger.models.calendar.CalendarEvent
import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.calendar.EventDraft
import chat.inly.messenger.models.calendar.SavedEvent
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/** Високосный год для даты без года: 29 февраля должно выбираться. */
private const val LEAP_YEAR = 2000

/** Форма [draft]. [current] — то же событие сейчас, [reminder] — сохранённый выбор этого телефона. */
@Composable
internal fun ColumnScope.ChatCalendarForm(
    draft: EventDraft,
    current: CalendarEvent?,
    reminder: CalendarReminder?,
    onChange: (EventDraft) -> Unit,
    onSave: (SavedEvent, CalendarReminder?) -> Unit,
    onCancel: () -> Unit,
) {
    // Выбор напоминания применяется вместе с событием.
    var chosen by remember { mutableStateOf(reminder) }
    val saved = draft.save(current)
    Column(
        modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.m),
    ) {
        if (draft.source == null) KindPicker(draft, onChange)
        InlyTextField(
            value = draft.title,
            onValueChange = { if (it.length <= CalendarChange.MAX_TITLE) onChange(draft.copy(title = it)) },
            placeholder = stringResource(
                if (draft.isBirthday) R.string.chat_calendar_birthday_hint else R.string.chat_calendar_event_hint,
            ),
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        if (draft.isBirthday) BirthdayFields(draft, onChange) else EventFields(draft, onChange)
        ReminderPicker(draft.isBirthday, chosen) { chosen = it }
    }
    InlyPrimaryButton(
        title = stringResource(R.string.contact_name_save),
        onClick = { saved?.let { onSave(it, chosen) } },
        modifier = Modifier.fillMaxWidth(),
        enabled = saved != null && (saved.change != null || chosen != reminder),
    )
    InlyQuietButton(title = stringResource(R.string.common_action_cancel), onClick = onCancel, fullWidth = true)
}

/** Вид выбирается только у нового события. */
@Composable
private fun KindPicker(draft: EventDraft, onChange: (EventDraft) -> Unit) {
    InlySegmentedPicker(
        title = stringResource(R.string.chat_calendar_event),
        options = persistentListOf(false, true),
        selected = draft.isBirthday,
        onSelect = { onChange(draft.copy(isBirthday = it)) },
    ) { stringResource(if (it) R.string.chat_calendar_birthday else R.string.chat_calendar_event) }
}

/** Дата и время начала в поясе телефона. */
@Composable
private fun EventFields(draft: EventDraft, onChange: (EventDraft) -> Unit) {
    // Системные диалоги показываются окном экрана.
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val day = draft.start.toLocalDate()
    val time = draft.start.toLocalTime()
    ValueRow(
        title = stringResource(R.string.chat_calendar_date),
        value = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(day),
        onClick = { askDay(context, day) { onChange(draft.copy(start = it.atTime(time))) } },
    )
    ValueRow(
        title = stringResource(R.string.chat_calendar_time),
        value = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(time),
        onClick = { askTime(context, time) { onChange(draft.copy(start = day.atTime(it))) } },
    )
    InlyHintText(
        text = stringResource(R.string.chat_calendar_zone, draft.zone.getDisplayName(TextStyle.FULL, locale)),
    )
}

/** Дата рождения: год по желанию. */
@Composable
private fun BirthdayFields(draft: EventDraft, onChange: (EventDraft) -> Unit) {
    // Системный диалог показывается окном экрана.
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val date = draft.birthday
    // Год виден в диалоге всегда, но без переключателя не сохраняется.
    var withYear by remember { mutableStateOf(date?.year != null) }
    var picked by remember { mutableStateOf(date?.let { LocalDate.of(it.year ?: LEAP_YEAR, it.month, it.day) }) }
    val apply = { day: LocalDate?, year: Boolean ->
        picked = day
        withYear = year
        onChange(draft.copy(birthday = day?.let { BirthDate(it.monthValue, it.dayOfMonth, it.year.takeIf { year }) }))
    }
    InlySwitchRow(
        title = stringResource(R.string.chat_calendar_year),
        checked = withYear,
        // Год из прежнего выбора мог быть случайным, поэтому дату с годом просим выбрать заново.
        onCheckedChange = { on -> apply(picked.takeUnless { on }, on) },
    )
    ValueRow(
        title = stringResource(R.string.chat_calendar_date),
        value = date?.let { birthDate(it, locale) } ?: stringResource(R.string.chat_calendar_pick),
        onClick = {
            askDay(context, picked ?: LocalDate.now().withYear(LEAP_YEAR), last = LocalDate.now()) {
                apply(it, withYear)
            }
        },
    )
    if (date?.isLeapDay == true) InlyHintText(text = stringResource(R.string.chat_calendar_leap))
}

/** «29 февраля» или «29 февраля 2000 г.» по языку телефона. */
private fun birthDate(date: BirthDate, locale: Locale): String {
    // Шаблон системы ставит день и месяц в порядке языка.
    val pattern = DateFormat.getBestDateTimePattern(locale, if (date.year == null) "dMMMM" else "dMMMMy")
    return DateTimeFormatter.ofPattern(pattern, locale)
        .format(LocalDate.of(date.year ?: LEAP_YEAR, date.month, date.day))
}

/** Личное напоминание. Разрешение на уведомления спрашиваем только при выборе. */
@Composable
private fun ReminderPicker(isBirthday: Boolean, chosen: CalendarReminder?, onChoose: (CalendarReminder?) -> Unit) {
    // Состояние разрешения перечитываем после ответа.
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(notificationsAllowed(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    // Час до дня рождения не предлагаем.
    val options = listOf(null) + CalendarReminder.entries.filter { !isBirthday || it != CalendarReminder.HOUR }
    InlyText(text = stringResource(R.string.chat_calendar_reminder), style = InlyTheme.typography.footnoteEmphasized)
    InlyPickerRow(
        title = stringResource(reminderTitle(chosen, isBirthday)),
        icon = InlyIcon.NOTIFICATIONS,
        value = "",
        items = options.map { option ->
            InlyMenuItem(
                title = stringResource(reminderTitle(option, isBirthday)),
                checked = option == chosen,
                onClick = {
                    onChoose(option)
                    if (option != null && !allowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
            )
        }.toImmutableList(),
    )
    if (chosen != null) {
        InlyHintText(text = stringResource(R.string.chat_calendar_reminder_hint))
        if (!allowed) InlyHintText(text = stringResource(R.string.chat_calendar_reminder_off))
    }
}

/** Уведомления Inly разрешены в системе. */
private fun notificationsAllowed(context: Context): Boolean =
    context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true

/** Подпись варианта. У дня рождения вместо времени начала утро. */
private fun reminderTitle(reminder: CalendarReminder?, isBirthday: Boolean): Int = when (reminder) {
    null -> R.string.chat_calendar_reminder_none
    CalendarReminder.HOUR ->
        if (isBirthday) R.string.chat_calendar_birthday_start else R.string.chat_calendar_reminder_hour
    CalendarReminder.START ->
        if (isBirthday) R.string.chat_calendar_birthday_start else R.string.chat_calendar_reminder_start
    CalendarReminder.DAY -> if (isBirthday) R.string.chat_calendar_birthday_day else R.string.chat_calendar_reminder_day
}

/** Строка с подписью и выбранным значением. */
@Composable
private fun ValueRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.formRow)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyText(text = title, modifier = Modifier.weight(1f))
        InlyText(text = value, color = InlyTheme.colors.accent)
    }
}

/** Системный выбор дня; [last] — самый поздний допустимый день. */
private fun askDay(context: Context, day: LocalDate, last: LocalDate? = null, onPick: (LocalDate) -> Unit) {
    // Месяц в этом диалоге считается с нуля.
    val dialog = DatePickerDialog(
        context,
        { _, year, month, dayOfMonth -> onPick(LocalDate.of(year, month + 1, dayOfMonth)) },
        day.year,
        day.monthValue - 1,
        day.dayOfMonth,
    )
    if (last != null) {
        dialog.datePicker.maxDate = last.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    dialog.show()
}

/** Системный выбор времени в формате телефона. */
private fun askTime(context: Context, time: LocalTime, onPick: (LocalTime) -> Unit) {
    TimePickerDialog(
        context,
        { _, hour, minute -> onPick(LocalTime.of(hour, minute)) },
        time.hour,
        time.minute,
        DateFormat.is24HourFormat(context),
    ).show()
}

@InlyPreviews
@Composable
private fun ChatCalendarFormPreview() {
    InlyPreviewSurface {
        Column {
            ChatCalendarForm(
                draft = EventDraft.new(isBirthday = false, now = 0, zone = ZoneId.of("UTC")),
                current = null,
                reminder = null,
                onChange = {},
                onSave = { _, _ -> },
                onCancel = {},
            )
        }
    }
}
