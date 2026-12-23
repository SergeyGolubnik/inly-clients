/*
 * ChatCalendarSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: показывает предстоящие и прошедшие события группы, открывает форму и подтверждает удаление.
 * Зачем: каждый видит время в своём поясе, а неотправленные изменения и новые участники заметны сразу.
 * Связи: ChatCalendar, GroupCalendar, ChatCalendarForm, InlyBottomSheet, InlyConfirmDialog.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.LifecycleStartEffect
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButtonStyle
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.CalendarUi
import chat.inly.messenger.features.communication.chat.presentation.ChatFormat
import chat.inly.messenger.features.communication.chat.presentation.LocalClock
import chat.inly.messenger.models.calendar.CalendarEvent
import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.calendar.EventDraft
import chat.inly.messenger.models.calendar.GroupCalendar
import chat.inly.messenger.models.calendar.SavedEvent

/** Предел высоты списка до прокрутки. */
private const val VISIBLE_ROWS = 8

/** Лист календаря одной группы. События обновляет история, локально держим только незаконченную форму. */
@Composable
internal fun ChatCalendarSheet(
    state: CalendarUi,
    onSave: (SavedEvent, CalendarReminder?) -> Unit,
    onRemove: (CalendarEvent) -> Unit,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    hasTimer: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // После поездки или ночи в фоне пояс и сегодняшний день перечитываем.
    var clock by remember { mutableStateOf(LocalClock.read()) }
    LifecycleStartEffect(Unit) {
        clock = LocalClock.read()
        onStopOrDispose { }
    }
    // Форма исчезнувшего события закрывается: его удалили на другом устройстве.
    var draft by remember { mutableStateOf<EventDraft?>(null) }
    val current = state.calendar.events.firstOrNull { it.id == draft?.source?.id }
    val form = draft?.takeIf { it.source == null || current != null }
    val title = when {
        form == null -> R.string.chat_calendar_title
        form.source == null -> R.string.chat_calendar_add
        else -> R.string.chat_calendar_edit
    }
    InlyBottomSheet(title = stringResource(title), onDismiss = onDismiss, modifier = modifier) {
        if (form == null) {
            CalendarNotices(state, hasTimer, onShare, onRetry)
            CalendarEvents(state, clock, onEdit = { draft = EventDraft.of(it, clock.now, clock.zone) }, onRemove)
            InlyPrimaryButton(
                title = stringResource(R.string.chat_calendar_add),
                onClick = { draft = EventDraft.new(isBirthday = false, now = clock.now, zone = clock.zone) },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            ChatCalendarForm(
                draft = form,
                current = current,
                reminder = form.source?.let { state.reminders[it.id] },
                onChange = { draft = it },
                onSave = { saved, reminder ->
                    draft = null
                    onSave(saved, reminder)
                },
                onCancel = { draft = null },
            )
        }
    }
}

/** Таймер чата, ожидание отправки и новые участники. */
@Composable
private fun ColumnScope.CalendarNotices(
    state: CalendarUi,
    hasTimer: Boolean,
    onShare: () -> Unit,
    onRetry: () -> Unit,
) {
    if (hasTimer) InlyHintText(text = stringResource(R.string.chat_calendar_timer))
    if (state.calendar.pending) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // До подтверждённого отказа отображаем обычную отправку.
            val retry = state.calendar.failedIds.isNotEmpty()
            val status = if (retry) R.string.chat_shopping_pending else R.string.chat_status_sending
            InlyHintText(text = stringResource(status), modifier = Modifier.weight(1f))
            if (retry) InlyQuietButton(title = stringResource(R.string.communication_action_retry), onClick = onRetry)
        }
    }
    if (state.canShare) {
        InlyHintText(text = stringResource(R.string.chat_calendar_share_hint))
        InlyQuietButton(title = stringResource(R.string.chat_calendar_share), onClick = onShare)
    }
}

/** Два раздела событий и подтверждение удаления. */
@Composable
private fun ColumnScope.CalendarEvents(
    state: CalendarUi,
    clock: LocalClock,
    onEdit: (CalendarEvent) -> Unit,
    onRemove: (CalendarEvent) -> Unit,
) {
    if (state.calendar.events.isEmpty()) {
        InlyHintText(text = stringResource(R.string.chat_calendar_empty))
        return
    }
    // Подтверждение относится к событию, а не к месту в списке.
    var deletingId by remember { mutableStateOf<String?>(null) }
    val deleting = state.calendar.events.firstOrNull { it.id == deletingId }
    val upcoming = state.calendar.upcoming(clock.zone, clock.today)
    val past = state.calendar.past(clock.zone, clock.today)
    LazyColumn(modifier = Modifier.weight(1f, fill = false).heightIn(max = InlySize.formRow * VISIBLE_ROWS)) {
        section(R.string.chat_calendar_upcoming, upcoming, state, clock, onEdit) { deletingId = it }
        section(R.string.chat_calendar_past, past, state, clock, onEdit) { deletingId = it }
    }
    if (deleting != null) {
        InlyConfirmDialog(
            title = stringResource(R.string.chat_calendar_remove),
            message = deleting.title,
            confirmTitle = stringResource(R.string.common_action_delete),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = {
                deletingId = null
                onRemove(deleting)
            },
            onDismiss = { deletingId = null },
            destructive = true,
        )
    }
}

/** Раздел событий с заголовком. */
private fun LazyListScope.section(
    title: Int,
    events: List<CalendarEvent>,
    state: CalendarUi,
    clock: LocalClock,
    onEdit: (CalendarEvent) -> Unit,
    onDelete: (String) -> Unit,
) {
    if (events.isEmpty()) return
    item(key = title) { InlyText(text = stringResource(title), style = InlyTheme.typography.footnoteEmphasized) }
    items(events, key = { it.id }) { event ->
        EventRow(event, clock, reminds = event.id in state.reminders, { onEdit(event) }, { onDelete(event.id) })
    }
}

/** Событие: касание открывает правку. */
@Composable
private fun EventRow(
    event: CalendarEvent,
    clock: LocalClock,
    reminds: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = InlySize.formRow)
                .clickable(
                    onClickLabel = stringResource(R.string.chat_calendar_edit),
                    role = Role.Button,
                    onClick = onEdit,
                ),
            verticalArrangement = Arrangement.Center,
        ) {
            InlyText(text = event.title)
            Row(
                horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InlyHintText(text = eventTime(event, clock), modifier = Modifier.weight(1f, fill = false))
                if (reminds) {
                    InlyIconImage(
                        icon = InlyIcon.NOTIFICATIONS,
                        contentDescription = stringResource(R.string.chat_calendar_private),
                        tint = InlyTheme.colors.textSecondary,
                    )
                }
            }
        }
        InlyIconButton(
            icon = InlyIcon.DELETE,
            contentDescription = stringResource(R.string.chat_shopping_remove_label, event.title),
            onClick = onDelete,
            style = InlyIconButtonStyle.MUTED,
        )
    }
}

/** «24 дек., 18:00» либо «24 дек. · День рождения · Исполняется 40». */
@Composable
private fun eventTime(event: CalendarEvent, clock: LocalClock): String {
    // Язык телефона и ближайший местный день события.
    val locale = LocalConfiguration.current.locales[0]
    val day = event.day(clock.zone, clock.today)
    val date = ChatFormat.dayTitle(day, clock.today, locale).resolve()
    val birthday = event.birthday ?: return "$date, ${ChatFormat.time(event.at ?: 0, locale, clock.zone)}"
    val age = birthday.age(day)?.let { stringResource(R.string.chat_calendar_turns, it) }
    return listOfNotNull(date, stringResource(R.string.chat_calendar_birthday), age).joinToString(" · ")
}

@InlyPreviews
@Composable
private fun ChatCalendarSheetPreview() {
    InlyPreviewSurface {
        ChatCalendarSheet(
            state = CalendarUi(GroupCalendar.from(emptyList())),
            onSave = { _, _ -> },
            onRemove = {},
            onShare = {},
            onRetry = {},
            onDismiss = {},
        )
    }
}
