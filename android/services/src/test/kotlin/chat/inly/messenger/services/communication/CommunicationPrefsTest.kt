/*
 * CommunicationPrefsTest.kt
 * Inly Android · Services · Общение · Тесты
 *
 * Что проверяет: имя контакта — из телефонной книги, если контакт связан с ней, иначе метка (C-0018, ADR-043).
 */

package chat.inly.messenger.services.communication

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Правило имени контакта. */
class CommunicationPrefsTest {
    /** Имя из книги сильнее метки; без связки — метка; без обеих — `null`. */
    @Test
    fun phoneNameWinsOverLabel() {
        // Дано: метки у a и b, имя из книги у a.
        val prefs = CommunicationPrefs(
            labels = mapOf("a" to "Аня", "b" to "Боря"),
            phoneNames = mapOf("a" to "Анна Петрова"),
        )

        // Тогда: a — из книги, b — метка, c — нет имени.
        assertEquals("Анна Петрова", prefs.label("a"))
        assertEquals("Боря", prefs.label("b"))
        assertNull(prefs.label("c"))
        assertTrue(prefs.isPhoneLinked("a"))
        assertFalse(prefs.isPhoneLinked("b"))
    }
}
