/*
 * ChatFormat.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: форматирует время сообщения («21:40»), начало дня и заголовок дня («Сегодня», «Вчера», «12 окт.»,
 * с годом — если не текущий) по языку и часовому поясу телефона; поверх — длительность голосового «0:07».
 * Зачем: чистые функции проверяются тестом без Android; язык и пояс приходят параметрами (в тестах — любые).
 * Связи: пользуются ChatRowBuilder и ChatTimelineBuilder; аналог на iOS — форматы ChatTimelineBuilder и
 * ChatAttachment+Display.
 */

package chat.inly.messenger.features.communication.chat.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

/** Форматы чата. */
internal object ChatFormat {
    /** Секунд в минуте. */
    private const val SECONDS_PER_MINUTE = 60

    /** Миллисекунд в секунде. */
    private const val MILLIS = 1_000

    /** Время сообщения [epochSeconds] в поясе [zone], коротко по языку [locale]. */
    fun time(epochSeconds: Long, locale: Locale, zone: ZoneId): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(
            Instant.ofEpochSecond(epochSeconds).atZone(zone),
        )

    /** День сообщения [epochSeconds] в поясе [zone]. */
    fun day(epochSeconds: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochSecond(epochSeconds).atZone(zone).toLocalDate()

    /** Заголовок дня [day] при сегодняшнем [today]: «Сегодня», «Вчера» или дата без года (год — если не текущий). */
    fun dayTitle(day: LocalDate, today: LocalDate, locale: Locale): UiText = when {
        day == today -> UiText.Res(R.string.chat_day_today)
        day == today.minusDays(1) -> UiText.Res(R.string.chat_day_yesterday)
        else -> UiText.Raw(dateWithoutYear(day, locale, withYear = day.year != today.year))
    }

    /** Длительность «0:07», «12:40» по миллисекундам [millis]. */
    fun duration(millis: Int): String {
        // Секунды целиком.
        val seconds = maxOf(0, millis) / MILLIS
        return "%d:%02d".format(Locale.ROOT, seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE)
    }

    /** Дата [day] коротким форматом языка; [withYear] = `false` убирает год из шаблона. */
    private fun dateWithoutYear(day: LocalDate, locale: Locale, withYear: Boolean): String {
        // Шаблон средней даты языка («d MMM y», «MMM d, y»).
        val pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(
            FormatStyle.MEDIUM,
            null,
            IsoChronology.INSTANCE,
            locale,
        )
        val clean = if (withYear) pattern else stripYear(pattern)
        return DateTimeFormatter.ofPattern(clean, locale).format(day)
    }

    /** Шаблон без года и лишних знаков вокруг него («d MMM y 'г'.» → «d MMM», «y年M月d日» → «M月d日»). */
    private fun stripYear(pattern: String): String =
        pattern.replace(YEAR, "").replace(Regex("\\s+"), " ").trim(' ', ',', '.', '/', '-')

    /** Год в шаблоне: сам знак `y`, следом его слово в кавычках или иероглиф года и знаки после. */
    private val YEAR = Regex("y+(?:'[^']*'|[年년])?[\\s.,/-]*")
}
