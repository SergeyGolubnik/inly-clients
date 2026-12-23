/*
 * BirthDate.kt
 * Inly Android · Models · Календарь
 *
 * Что делает: хранит месяц, день и необязательный год рождения и находит ближайший день рождения.
 * Зачем: календарная дата не должна сдвигаться при смене часового пояса (ADR-103).
 * Связи: CalendarChange, CalendarEvent, поле bday в groups.md.
 */

package chat.inly.messenger.models.calendar

import java.time.DateTimeException
import java.time.LocalDate
import java.time.MonthDay

/**
 * Дата рождения без времени и пояса.
 *
 * @property month месяц 1…12.
 * @property day день месяца, 29 февраля допустимо.
 * @property year год рождения; `null` — не указан.
 */
public data class BirthDate(val month: Int, val day: Int, val year: Int? = null) {
    /** Дата существует, с годом проверяем и високосность. */
    public val valid: Boolean
        get() = try {
            MonthDay.of(month, day)
            if (year != null) LocalDate.of(year, month, day)
            year == null || year in MIN_YEAR..MAX_YEAR
        } catch (_: DateTimeException) {
            false
        }

    /** День рождения 29 февраля — особый случай невисокосного года. */
    public val isLeapDay: Boolean get() = month == LEAP_MONTH && day == LEAP_DAY

    /** Когда отмечаем в году [year]. 29 февраля в невисокосный год — 28 февраля. */
    public fun inYear(year: Int): LocalDate = MonthDay.of(month, day).atYear(year)

    /** Ближайший день рождения, начиная с [from] включительно. */
    public fun next(from: LocalDate): LocalDate =
        inYear(from.year).takeIf { !it.isBefore(from) } ?: inYear(from.year + 1)

    /** Сколько исполняется в день [on]; `null` — год не указан или ещё не наступил. */
    public fun age(on: LocalDate): Int? = year?.let { on.year - it }?.takeIf { it > 0 }

    /** Пределы контракта. */
    public companion object {
        /** Самый ранний год рождения. */
        public const val MIN_YEAR: Int = 1900

        /** Самый поздний год рождения. */
        public const val MAX_YEAR: Int = 2100

        /** Февраль. */
        private const val LEAP_MONTH = 2

        /** Добавочный день високосного года. */
        private const val LEAP_DAY = 29
    }
}
