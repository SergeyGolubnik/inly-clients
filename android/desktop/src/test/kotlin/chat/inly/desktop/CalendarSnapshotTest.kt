/*
 * CalendarSnapshotTest.kt
 * Inly Android · Десктоп · Тесты
 *
 * Что делает: снимки календаря и формы в обеих темах, разбор набранной даты.
 * Зачем: видеть разделы списка и форму, не принимать несуществующие даты.
 * Связи: CalendarPane, CalendarForm, CalendarLabels, SnapshotRenderer.
 */
package chat.inly.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import chat.inly.desktop.ui.CalendarLabels
import chat.inly.desktop.ui.CalendarPane
import chat.inly.desktop.ui.filled
import chat.inly.messenger.models.calendar.BirthDate
import chat.inly.messenger.models.calendar.CalendarEvent
import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.calendar.EventDraft
import chat.inly.messenger.models.calendar.GroupCalendar
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Календарь группы на десктопе. */
class CalendarSnapshotTest {
    /** Пояс проверки. */
    private val zone = ZoneId.of("Europe/Moscow")

    /** 24 декабря 2026, 19:00 в Москве. */
    private val evening = 1_798_128_000L

    /** Список с очередью и форма дня рождения. */
    @Test fun themes() {
        // Локальные тестовые события.
        val dinner = CalendarEvent("dinner", "Dinner at grandma's", evening, null, 1)
        val anna = CalendarEvent("anna", "Anna", null, BirthDate(2, 29, 1988), 2)
        val past = CalendarEvent("past", "School concert", evening - 86_400 * 3, null, 1)
        val calendar = GroupCalendar(listOf(dinner, anna, past), pending = true, failedIds = listOf("unsent"))
        for (dark in listOf(false, true)) {
            for ((name, draft) in listOf("list" to null, "form" to EventDraft.of(anna, evening, zone))) {
                // Снимок для просмотра.
                val file = File("build/snapshots/calendar-$name-${if (dark) "dark" else "light"}.png")
                renderSnapshot(file, 560, 560, dark) {
                    Box(Modifier.background(InlyDesktop.colors.screenBackground)) {
                        CalendarPane(
                            calendar, mapOf("dinner" to CalendarReminder.HOUR), { _, _ -> }, {}, {}, {},
                            canShare = true, disappearing = true, zone = zone, now = evening - 86_400, editing = draft,
                        )
                    }
                }
                assertTrue(file.length() > 0)
            }
        }
    }

    /** Набранные дата и время. */
    @Test fun typedDates() {
        assertEquals(LocalDate.of(2026, 12, 5), CalendarLabels.date(" 5.12.2026 "))
        assertEquals(LocalTime.of(9, 5), CalendarLabels.time("9:05"))
        assertEquals(BirthDate(2, 29), CalendarLabels.birthDate("29.02"))
        for (bad in listOf("31.02.2026", "5.12", "2026-12-05", "")) assertNull(bad, CalendarLabels.date(bad))
        for (bad in listOf("29.02.2001", "30.02", "1.13", "1.1.99")) assertNull(bad, CalendarLabels.birthDate(bad))
        for (bad in listOf("24:00", "9", "9:60")) assertNull(bad, CalendarLabels.time(bad))
        // Нетронутое время сохраняет невидимые секунды, новое — без них.
        val event = CalendarEvent("e", "A", evening + 7, null, 1)
        val draft = EventDraft.of(event, evening, zone)
        assertNull(checkNotNull(filled(draft, "24.12.2026", "19:00", "")?.save(event)).change)
        assertEquals(LocalDateTime.parse("2026-12-24T19:30"), filled(draft, "24.12.2026", "19:30", "")?.start)
        assertNull(filled(draft, "24.12.2026", "", ""))
    }
}
