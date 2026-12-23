/*
 * PlannedReminder.kt
 * Inly Android · Models · Календарь
 *
 * Что делает: описывает один момент напоминания.
 * Зачем: отметка о показе отличает перенесённое событие от уже показанного.
 * Связи: ReminderPlan, CalendarReminders, DesktopReminders.
 */

package chat.inly.messenger.models.calendar

import java.time.LocalDate

/**
 * Одно напоминание.
 *
 * @property chatKey ключ чата группы.
 * @property event событие в текущем состоянии.
 * @property reminder выбор на этом устройстве.
 * @property day местный день события.
 * @property fireAt когда показать, секунды Unix.
 */
public data class PlannedReminder(
    val chatKey: String,
    val event: CalendarEvent,
    val reminder: CalendarReminder,
    val day: LocalDate,
    val fireAt: Long,
) {
    /** Отметка о показе. После переноса события она другая, поэтому напоминание придёт снова. */
    public val mark: String
        get() = "${CalendarReminder.key(chatKey, event.id)}|${reminder.wire}|${event.at ?: day}"
}
