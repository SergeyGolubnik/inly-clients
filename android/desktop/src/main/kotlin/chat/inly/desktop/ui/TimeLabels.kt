/*
 * TimeLabels.kt
 * Inly · Десктоп · Время в списке и ленте
 *
 * Что делает: подписи времени — «21:14» у сообщения, «21:14» / «вчера» / «пн» / «13.11.25» в строке чата,
 * «Сегодня» / «Вчера» / «13 ноября» над днём ленты (C-0063).
 * Зачем: как в мобильных клиентах — время и разделители дней делают переписку читаемой.
 * Связи: ChatListPane, ChatPane; время сообщений — секунды Unix (ChatMessage.createdAt).
 */
package chat.inly.desktop.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Подписи времени; [zone] и [today] — параметры, чтобы тест не зависел от часов компьютера. */
object TimeLabels {
    /** Сколько дней назад день ещё подписывается днём недели. */
    private const val WEEK_DAYS = 6L

    private fun dateOf(seconds: Long, zone: ZoneId): LocalDate = Instant.ofEpochSecond(seconds).atZone(zone).toLocalDate()

    /** Часы и минуты: «21:14». */
    fun clock(seconds: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochSecond(seconds).atZone(zone))

    /** Строка чата: сегодня — время, вчера — «вчера», за неделю — день недели, раньше — дата. */
    fun short(seconds: Long, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone)): String {
        val date = dateOf(seconds, zone)
        return when {
            date == today -> clock(seconds, zone)
            date == today.minusDays(1) -> DesktopStrings.yesterday.lowercase()
            date.isAfter(today.minusDays(WEEK_DAYS + 1)) && date.isBefore(today) ->
                date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            else -> DateTimeFormatter.ofPattern("dd.MM.yy").format(date)
        }
    }

    /** День и время отложенного (C-0069): «9 дек., 21:00»; в другом году — с годом. */
    fun dateTime(seconds: Long, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone)): String {
        val date = dateOf(seconds, zone)
        val day = DateTimeFormatter.ofPattern(if (date.year == today.year) "d MMM" else "d MMM yyyy", Locale.getDefault())
        return "${day.format(date)}, ${clock(seconds, zone)}"
    }

    /** Ключ дня для разделителей ленты. */
    fun day(seconds: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = dateOf(seconds, zone)

    /** Заголовок дня: «Сегодня», «Вчера», «13 ноября», в другом году — «13 ноября 2025». */
    fun dayTitle(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
        today -> DesktopStrings.today
        today.minusDays(1) -> DesktopStrings.yesterday
        else -> DateTimeFormatter.ofPattern(if (date.year == today.year) "d MMMM" else "d MMMM yyyy", Locale.getDefault())
            .format(date)
    }
}
