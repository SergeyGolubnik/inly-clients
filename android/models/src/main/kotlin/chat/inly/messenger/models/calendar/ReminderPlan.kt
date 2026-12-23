/*
 * ReminderPlan.kt
 * Inly Android · Models · Календарь
 *
 * Что делает: по истории, выбору на устройстве и часовому поясу считает моменты напоминаний.
 * Зачем: один расчёт для будильника Android и таймера десктопа, без системных вызовов.
 * Связи: GroupCalendar, CalendarReminder, CalendarAlarms, DesktopReminders.
 */

package chat.inly.messenger.models.calendar

import chat.inly.messenger.models.messages.ChatMessage
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * Расчёт напоминаний.
 *
 * @property reminders все ближайшие напоминания, ранние первыми.
 * @property now момент расчёта, секунды Unix.
 */
public data class ReminderPlan(val reminders: List<PlannedReminder>, val now: Long) {
    /** Пора показать: время подошло недавно, событие ещё актуально, показа не было. */
    public fun due(shown: Set<String>, zone: ZoneId): List<PlannedReminder> {
        // День рождения актуален до конца своего дня.
        val today = Instant.ofEpochSecond(now).atZone(zone).toLocalDate()
        return reminders.filter { item ->
            // Начавшееся событие ещё час актуально, день рождения — до конца дня.
            val at = item.event.at
            val current = if (at != null) at > now - LATE_START_S else !item.day.isBefore(today)
            current && item.fireAt in (now - LATE_S)..now && item.mark !in shown
        }
    }

    /** Ближайшее будущее напоминание. */
    public val nextAt: Long? get() = reminders.firstOrNull { it.fireAt > now }?.fireAt

    /** Расчёт из состояния приложения. */
    public companion object {
        /** Сколько ждём пропущенного показа, например при выключенном телефоне. */
        private const val LATE_S = 12 * 3600L

        /** Обычное событие, начавшееся раньше, уже не напоминаем. */
        private const val LATE_START_S = 3600L

        /** Напоминание за час. */
        private const val HOUR_S = 3600L

        /** Утро дня рождения по местному времени. */
        private val MORNING: LocalTime = LocalTime.of(9, 0)

        /**
         * Напоминания по выбору [choices] для групп [active], где человек состоит. Удалённые события и покинутые
         * группы выпадают сами.
         */
        public fun of(
            chats: Map<String, List<ChatMessage>>,
            choices: Map<String, CalendarReminder>,
            active: Set<String>,
            now: Long,
            zone: ZoneId,
        ): ReminderPlan {
            // Без выбора историю не читаем.
            val keys = active.filter { key -> choices.keys.any { it.startsWith(CalendarReminder.prefix(key)) } }
            val items = keys.flatMap { key ->
                GroupCalendar.from(chats[key].orEmpty()).events.flatMap { event ->
                    choices[CalendarReminder.key(key, event.id)]?.let { planned(key, event, it, now, zone) }.orEmpty()
                }
            }
            return ReminderPlan(items.sortedWith(compareBy({ it.fireAt }, { it.mark })), now)
        }

        /**
         * Отметки моментов, которые уже прошли при выборе напоминания. Человек сам видит событие, поэтому
         * сразу показывать уведомление не нужно.
         */
        public fun passed(
            chatKey: String,
            event: CalendarEvent,
            reminder: CalendarReminder,
            now: Long,
            zone: ZoneId,
        ): Set<String> =
            planned(chatKey, event, reminder, now, zone).filter { it.fireAt <= now }.mapTo(mutableSetOf()) { it.mark }

        /** Моменты одного события. У дня рождения берём текущий и следующий год. */
        private fun planned(
            key: String,
            event: CalendarEvent,
            reminder: CalendarReminder,
            now: Long,
            zone: ZoneId,
        ): List<PlannedReminder> {
            // Местный день расчёта.
            val today = Instant.ofEpochSecond(now).atZone(zone).toLocalDate()
            val birthday = event.birthday
            if (birthday == null) {
                // «За день» — то же местное время накануне, даже при переводе часов.
                val at = event.at ?: return emptyList()
                val start = Instant.ofEpochSecond(at).atZone(zone)
                val fire = when (reminder) {
                    CalendarReminder.START -> at
                    CalendarReminder.HOUR -> at - HOUR_S
                    CalendarReminder.DAY -> start.minusDays(1).toEpochSecond()
                }
                return listOf(PlannedReminder(key, event, reminder, start.toLocalDate(), fire))
            }
            // Час для дня рождения не имеет смысла, считаем его напоминанием в сам день.
            val before = if (reminder == CalendarReminder.DAY) 1L else 0L
            val first = birthday.next(today)
            return listOf(first, birthday.next(first.plusDays(1))).map { day ->
                // Девять утра в поясе телефона.
                val fire = day.minusDays(before).atTime(MORNING).atZone(zone).toEpochSecond()
                PlannedReminder(key, event, reminder, day, fire)
            }
        }
    }
}
