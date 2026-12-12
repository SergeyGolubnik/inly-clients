/*
 * MessagesPresenceTest.kt
 * Inly Android · Тесты · Сообщения
 *
 * Что проверяет: канал устройства не гаснет, когда поверх главного окна открыли окно группового звонка (порядок
 * Android: новое onStart, потом старое onStop), и держится свёрнутым звонком (ERR-0123).
 */

package chat.inly.messenger.app.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagesPresenceTest {
    private val calls = mutableListOf<String>()
    private val presence = MessagesPresence(activate = { calls += "on" }, deactivate = { calls += "off" })

    @Test fun callWindowOverMainKeepsChannel() {
        presence.windowShown()
        presence.windowShown()
        presence.windowHidden()
        assertEquals(listOf("on"), calls)
        assertTrue(presence.anyWindowShown)
        presence.windowHidden()
        assertEquals(listOf("on", "off"), calls)
        assertFalse(presence.anyWindowShown)
    }

    @Test fun minimizedGroupCallKeepsChannelUntilItEnds() {
        presence.windowShown()
        presence.groupCall(true)
        presence.windowHidden()
        assertEquals(listOf("on"), calls)
        presence.groupCall(false)
        assertEquals(listOf("on", "off"), calls)
        presence.groupCall(true)
        assertEquals(listOf("on", "off", "on"), calls)
    }

    @Test fun extraHideNeverGoesNegative() {
        presence.windowHidden()
        presence.windowShown()
        assertEquals(listOf("on"), calls)
    }
}
