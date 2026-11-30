/*
 * BackendPushTapsTest.kt
 * Inly Android · Services · Тесты · Пуши
 *
 * Что делает: проверяет переход по ссылке приложения: место ждёт корень и гаснет после перехода.
 * Зачем: без места ссылка открывает не тот экран.
 * Связи: проверяет BackendPushTaps.
 */

package chat.inly.messenger.services.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Тесты переходов по ссылке приложения. */
class BackendPushTapsTest {
    /** Ссылка `inly://translator`: место ждёт корень и гаснет после перехода. Место — старое «translator»: значение
     * осталось алиасом вкладки «Чаты», такие ссылки ещё бывают. */
    @Test
    fun urlLinkWaitsForRoot() {
        // Дано: переходы по ссылке приложения.
        val taps = BackendPushTaps()

        // Когда: пришла ссылка, затем корень перешёл.
        taps.openLink(PushLink.TRANSLATOR)
        val waiting = taps.link.value // место до перехода
        taps.linkHandled()

        // Тогда: место ждало корень и погасло.
        assertEquals(PushLink.TRANSLATOR, waiting)
        assertNull(taps.link.value)
    }
}
