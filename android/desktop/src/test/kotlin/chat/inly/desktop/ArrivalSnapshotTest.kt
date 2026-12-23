/*
 * ArrivalSnapshotTest.kt
 * Inly Android · Десктоп · Тесты
 *
 * Что делает: снимки чата и проверки выбора адресата, языка и статуса фразы.
 * Зачем: статус отправки не должен обещать доставку без квитанции.
 * Связи: ChatPane, ArrivalMenu, DesktopStrings и SnapshotRenderer.
 */
package chat.inly.desktop

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import chat.inly.desktop.ui.ChatPane
import chat.inly.desktop.ui.DesktopStrings
import chat.inly.desktop.ui.LocationMap
import chat.inly.desktop.ui.arrivalStatus
import chat.inly.desktop.ui.arrivalTarget
import chat.inly.desktop.ui.details
import chat.inly.desktop.ui.shownPlaces
import chat.inly.desktop.ui.timeLabel
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.messages.ArrivalKind
import chat.inly.messenger.models.messages.ArrivalMark
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Собственные сообщения и статусы. */
class ArrivalSnapshotTest {
    /** Фраза в личном чате с принятым сервером сообщением. */
    private val row = ChatMessage(
        "1", "one", "family", true, text = "Home · 2026-12-22 18:05", createdAt = 1_798_000_000L, arrival = true,
    )

    /** Ожидание сети с кнопкой повтора. */
    private val waiting = row.copy(id = "2", clientId = "two", delivery = MessageDelivery.FAILED, failureCode = "network")

    /** Удалённые, заблокированные и пропавшие адресаты недоступны. */
    @Test fun targetAndReceipts() {
        // Единственный доступный контакт.
        val peer = Contact("family")
        assertEquals(peer.id, arrivalTarget(peer.id, listOf(peer), null))
        assertNull(arrivalTarget(peer.id, listOf(peer.copy(blocked = true)), null))
        assertNull(arrivalTarget(peer.id, listOf(peer.copy(deleted = true)), null))
        assertNull(arrivalTarget("other", listOf(peer), null))
        assertNull(arrivalTarget("g:family", listOf(peer), null))
        assertNull(row.copy(arrival = false).arrivalStatus())
        assertNull(row.copy(outgoing = false).arrivalStatus())
        assertNull(row.copy(deleted = true).arrivalStatus())
        assertEquals(DesktopStrings.arrivalWaiting, waiting.arrivalStatus())
        assertEquals(DesktopStrings.arrivalFailed, waiting.copy(failureCode = "server").arrivalStatus())
        assertEquals(DesktopStrings.arrivalSending, row.copy(delivery = MessageDelivery.SENDING).arrivalStatus())
        assertEquals(DesktopStrings.arrivalSent, row.arrivalStatus())
        assertEquals(DesktopStrings.arrivalDelivered, row.copy(deliveredAt = 1).arrivalStatus())
        assertEquals(DesktopStrings.arrivalRead, row.copy(readAt = 2).arrivalStatus())
        assertEquals(DesktopStrings.arrivalGroupRead, row.copy(contactId = "g:family", readAt = 2).arrivalStatus())
    }

    /** Узкое окно в обеих темах. */
    @Test fun arrivalThemes() {
        for (dark in listOf(false, true)) {
            // Отдельный снимок каждой темы.
            val name = if (dark) "dark" else "light"
            renderSnapshot(File("build/snapshots/arrival-$name.png"), 520, 460, dark) {
                ChatPane(
                    title = "Family",
                    messages = listOf(row.copy(deliveredAt = 1), waiting.copy(text = "Arrived · 2026-12-22 19:12")),
                    onSend = {},
                    initialDraft = "Keep this draft",
                    arrivalKey = "family",
                    modifier = Modifier.background(InlyDesktop.colors.screenBackground),
                )
            }
        }
    }

    /** Карточки отметок и геопозиции (C-0121, C-0118) в обеих темах; карта — без сети. */
    @Test fun cardThemes() {
        val at = 1_798_000_000L
        val mark = ArrivalMark.at(ArrivalKind.HOME, "I’m home", at, ZoneId.systemDefault())
        val live = ChatLocation(52.52, 13.40, 15, at, 900, until = at + 900)
        val cards = listOf(
            row.copy(id = "h", outgoing = false, arrival = false, arrivalMark = mark),
            row.copy(id = "o", arrivalMark = mark, readAt = 1),
            row.copy(id = "l", arrival = false, outgoing = false, location = live, editedAt = at),
            row.copy(id = "e", arrival = false, location = live.finished()),
        )
        assertEquals(listOf("l"), shownPlaces(cards, "l").map { it.id })
        assertEquals(3, live.details().size)
        assertEquals(listOf(DesktopStrings.locationEnded), live.finished().details())
        val far = ZoneOffset.ofTotalSeconds((OffsetDateTime.parse(mark.sentAt).offset.totalSeconds + 7_200) % 50_000)
        assertTrue(DesktopStrings.senderTime("").trimStart(',', ' ') in mark.timeLabel(at, far))
        for (dark in listOf(false, true)) {
            val name = if (dark) "dark" else "light"
            renderSnapshot(File("build/snapshots/cards-$name.png"), 560, 1100, dark) {
                ChatPane(
                    title = "Family",
                    messages = cards,
                    onSend = {},
                    arrivalKey = "family",
                    modifier = Modifier.background(InlyDesktop.colors.screenBackground),
                )
            }
            renderSnapshot(File("build/snapshots/map-$name.png"), 760, 560, dark) {
                LocationMap(shownPlaces(cards, "l"), { "Anna" }, null) {}
            }
        }
    }
}
