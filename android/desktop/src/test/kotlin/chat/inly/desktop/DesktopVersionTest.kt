package chat.inly.desktop

import chat.inly.messenger.services.desktop.DesktopVersion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopVersionTest {
    @Test
    fun comparesNumerically() {
        assertTrue(DesktopVersion.isNewer("1.10.0", "1.9.3"))
        assertTrue(DesktopVersion.isNewer("1.0.1", "1.0"))
        assertFalse(DesktopVersion.isNewer("1.0.0", "1.0"))
        assertFalse(DesktopVersion.isNewer("1.0.0", "1.2.0"))
        assertFalse(DesktopVersion.isNewer("2.0.0", "dev"))
        assertFalse(DesktopVersion.isNewer("x", "1.0.0"))
    }
}
