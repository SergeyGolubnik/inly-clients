/*
 * PushLinkTest.kt
 * Inly Android · Services · Тесты · Пуши
 *
 * Что делает: проверяет разбор ссылок `inly://<место>`: своя схема и известное место — переход, остальное — нет.
 * Зачем: ссылки стоят в событиях Google Play и рекламе; чужая схема или неизвестное место не должны открывать экран.
 * Связи: проверяет PushLink.fromUrl; значения мест сверяет ServerPushTest.
 */

package chat.inly.messenger.services.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Тесты ссылок в приложение. */
class PushLinkTest {
    /** Каждое известное место открывается ссылкой своей схемы, регистр не важен. */
    @Test
    fun knownPlacesOpen() {
        // Дано: все места приложения.
        for (link in PushLink.entries) {
            // Когда/тогда: ссылка в любом регистре даёт то же место.
            assertEquals(link, PushLink.fromUrl("inly", link.wire))
            assertEquals(link, PushLink.fromUrl("Inly", link.wire.uppercase()))
        }
    }

    /** Чужая схема, пустое и неизвестное место не открывают ничего. */
    @Test
    fun foreignAndUnknownAreIgnored() {
        // Дано: чужая схема и неподходящие места.
        // Когда/тогда: ничего не открывается.
        assertNull(PushLink.fromUrl("https", "translator"))
        assertNull(PushLink.fromUrl(null, "translator"))
        assertNull(PushLink.fromUrl("inly", null))
        assertNull(PushLink.fromUrl("inly", ""))
        assertNull(PushLink.fromUrl("inly", "c"))
    }
}
