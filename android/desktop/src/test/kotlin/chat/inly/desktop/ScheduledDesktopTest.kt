/*
 * ScheduledDesktopTest.kt
 * Inly · Десктоп · Тесты · Отложенные
 *
 * Что проверяет: отложенные (C-0069) на десктопе — плашка берёт только свои отложенные по времени отправки,
 * поиск по чатам и время «9 дек., 21:00» их не путают с отправленными.
 * Связи: ScheduledBar.kt (scheduledOf), MessageSearch.kt, TimeLabels.dateTime.
 */
package chat.inly.desktop

import chat.inly.desktop.ui.MessageSearch
import chat.inly.desktop.ui.TimeLabels
import chat.inly.desktop.ui.scheduledOf
import chat.inly.messenger.models.messages.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ScheduledDesktopTest {
    private fun message(id: String, text: String, deliverAt: Long? = null, deleted: Boolean = false) = ChatMessage(
        id = id,
        clientId = null,
        contactId = "C-1",
        outgoing = true,
        text = text,
        createdAt = 100,
        deleted = deleted,
        deliverAt = deliverAt,
    )

    @Test
    fun scheduledOfKeepsOnlyScheduledSortedByDeliveryTime() {
        val messages = listOf(
            message("a", "сейчас"),
            message("b", "позже", deliverAt = 2_000),
            message("c", "раньше", deliverAt = 1_000),
            message("d", "удалённое", deliverAt = 500, deleted = true),
        )
        assertEquals(listOf("c", "b"), scheduledOf(messages).map { it.id })
    }

    @Test
    fun searchSkipsScheduled() {
        val chats = mapOf("C-1" to listOf(message("a", "привет"), message("b", "привет позже", deliverAt = 2_000)))
        val found = MessageSearch.search(chats, "привет") { "Аня" }
        assertEquals(listOf("a"), found.map { it.id })
    }

    @Test
    fun dateTimeShowsDayAndClock() {
        // 9 декабря 2026, 21:00 UTC.
        val at = LocalDate.of(2026, 12, 9).atTime(21, 0).toEpochSecond(ZoneOffset.UTC)
        val text = TimeLabels.dateTime(at, ZoneOffset.UTC, today = LocalDate.of(2026, 12, 8))
        assertTrue(text, text.startsWith("9 ") && text.endsWith(", 21:00"))
    }
}
