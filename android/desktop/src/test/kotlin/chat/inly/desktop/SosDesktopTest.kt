/*
 * SosDesktopTest.kt
 * Inly Android · Десктоп · Тесты
 *
 * Что делает: проверяет уведомление о SOS и карточки в обеих темах.
 * Зачем: повторная или устаревшая тревога пугает не меньше пропущенной (C-0117).
 * Связи: SosAlerts, SosCard.
 */
package chat.inly.desktop

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import chat.inly.desktop.ui.ChatPane
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.SosKind
import chat.inly.messenger.models.messages.SosMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId

/** SOS на компьютере. */
class SosDesktopTest {
    private val at = 1_798_000_000L

    private fun row(kind: SosKind, number: Int, outgoing: Boolean = false): ChatMessage {
        val mark = SosMark.at(kind, "11111111-2222-4333-8444-55555555555$number", at, ZoneId.systemDefault())
        return ChatMessage("$kind$number$outgoing", "c$kind$number$outgoing", "mum", outgoing, text = "SOS", createdAt = at, sos = mark)
    }

    /** Один раз, только чужой, только свежий и не отменённый. */
    @Test fun noticeOnce() {
        val alerts = SosAlerts { at + 5 }
        val on = row(SosKind.ON, 1)
        assertEquals(listOf(SosAlerts.Item("mum", SosKind.ON)), alerts.fresh(mapOf("mum" to listOf(on, row(SosKind.ON, 2, true)))))
        assertTrue(alerts.fresh(mapOf("mum" to listOf(on))).isEmpty())
        val both = mapOf("mum" to listOf(on, row(SosKind.OFF, 1)))
        assertEquals(listOf(SosAlerts.Item("mum", SosKind.OFF)), alerts.fresh(both))
        assertEquals(listOf(SosKind.OFF), SosAlerts { at + 5 }.fresh(both).map { it.kind })
        assertTrue(SosAlerts { at + 601 }.fresh(both).isEmpty())
    }

    /** Идущий, отменённый и отбой. */
    @Test fun cards() {
        for (dark in listOf(false, true)) {
            renderSnapshot(File("build/snapshots/sos-${if (dark) "dark" else "light"}.png"), 560, 900, dark) {
                ChatPane(
                    title = "Mum",
                    messages = listOf(row(SosKind.ON, 1), row(SosKind.OFF, 1), row(SosKind.ON, 2)),
                    onSend = {},
                    modifier = Modifier.background(InlyDesktop.colors.screenBackground),
                )
            }
        }
    }
}
