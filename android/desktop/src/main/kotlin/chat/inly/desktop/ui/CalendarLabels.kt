/*
 * CalendarLabels.kt
 * Inly Android · Десктоп · Чат
 *
 * Что делает: подписывает события и напоминания и разбирает дату и время, набранные с клавиатуры.
 * Зачем: разбор и подписи проверяются без окна, а неверная дата не должна сохраниться молча.
 * Связи: CalendarPane, CalendarForm, CalendarAlerts, TimeLabels.
 */
package chat.inly.desktop.ui

import chat.inly.messenger.models.calendar.BirthDate
import chat.inly.messenger.models.calendar.CalendarEvent
import chat.inly.messenger.models.calendar.CalendarReminder
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Подписи и разбор ввода календаря. */
object CalendarLabels {
    /** День, месяц и необязательный год. */
    private val dateText = Regex("""(\d{1,2})[./](\d{1,2})(?:[./](\d{4}))?""")

    /** Часы и минуты. */
    private val timeText = Regex("""(\d{1,2})[:.](\d{2})""")

    /** «Сегодня, 18:00» либо «24 декабря · День рождения · Исполняется 40». */
    fun details(event: CalendarEvent, zone: ZoneId, today: LocalDate): String {
        // Дата, вид и возраст.
        val day = event.day(zone, today)
        val date = TimeLabels.dayTitle(day, today)
        val birthday = event.birthday ?: return "$date, ${TimeLabels.clock(event.at ?: 0, zone)}"
        val age = birthday.age(day)?.let(DesktopStrings::calendarTurns)
        return listOfNotNull(date, DesktopStrings.calendarBirthday, age).joinToString(" · ")
    }

    /** Подпись варианта напоминания. У дня рождения вместо времени начала утро. */
    fun reminder(reminder: CalendarReminder?, isBirthday: Boolean): String = when (reminder) {
        null -> DesktopStrings.calendarReminderNone
        CalendarReminder.DAY -> if (isBirthday) DesktopStrings.calendarBirthdayDay else DesktopStrings.calendarReminderDay
        CalendarReminder.HOUR ->
            if (isBirthday) DesktopStrings.calendarBirthdayStart else DesktopStrings.calendarReminderHour
        CalendarReminder.START ->
            if (isBirthday) DesktopStrings.calendarBirthdayStart else DesktopStrings.calendarReminderStart
    }

    /** Дата события; `null` — не дата или без года. */
    fun date(text: String): LocalDate? {
        // Части даты.
        val (day, month, year) = dateText.matchEntire(text.trim())?.destructured ?: return null
        if (year.isEmpty()) return null
        return try {
            LocalDate.of(year.toInt(), month.toInt(), day.toInt())
        } catch (_: DateTimeException) {
            null
        }
    }

    /** Дата рождения, год по желанию; `null` — такой даты нет. */
    fun birthDate(text: String): BirthDate? {
        // Части даты.
        val (day, month, year) = dateText.matchEntire(text.trim())?.destructured ?: return null
        return BirthDate(month.toInt(), day.toInt(), year.toIntOrNull()).takeIf { it.valid }
    }

    /** Время события; `null` — не время. */
    fun time(text: String): LocalTime? {
        // Части времени.
        val (hour, minute) = timeText.matchEntire(text.trim())?.destructured ?: return null
        return try {
            LocalTime.of(hour.toInt(), minute.toInt())
        } catch (_: DateTimeException) {
            null
        }
    }

    /** Дата для поля ввода. */
    fun input(date: LocalDate): String = "%02d.%02d.%04d".format(date.dayOfMonth, date.monthValue, date.year)

    /** Дата рождения для поля ввода. */
    fun input(date: BirthDate): String =
        "%02d.%02d".format(date.day, date.month) + date.year?.let { ".%04d".format(it) }.orEmpty()

    /** Время для поля ввода. */
    fun input(time: LocalTime): String = "%02d:%02d".format(time.hour, time.minute)
}
