/*
 * BackendPushTapsTest.kt
 * Inly Android · Services · Тесты · Пуши
 *
 * Что делает: проверяет касание пуша: открытие уходит на сервер по идентификатору отправки, место ждёт корень и
 * гаснет после перехода.
 * Зачем: без отметки открытий владелец не видит, какие советы работают; без места пуш открывает не тот экран.
 * Связи: проверяет BackendPushTaps с FakePushBackend.
 */

package chat.inly.messenger.services.push

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты касаний пушей. */
@OptIn(ExperimentalCoroutinesApi::class)
class BackendPushTapsTest {
    /** Сервер пушей. */
    private val backend = FakePushBackend()

    /** Касание пуша сервера: открытие на сервере, место для корня; после перехода — пусто. Место — старое «translator»:
     * такой пуш ещё приходит, а значение осталось алиасом вкладки «Чаты». */
    @Test
    fun tapCountsOpenAndWaitsForRoot() = runTest {
        // Дано: касания над сервером теста.
        val taps = taps()
        // Касание старого пуша.
        val tap = PushTap.of(send = SEND, campaign = "d0_welcome", link = PushLink.TRANSLATOR.wire)

        // Когда: касание, затем корень перешёл.
        taps.opened(tap)
        val waiting = taps.link.value // место до перехода
        taps.linkHandled()

        // Тогда: открытие отмечено, место ждало корень и погасло.
        assertEquals(listOf(SEND), backend.opened)
        assertEquals(PushLink.TRANSLATOR, waiting)
        assertNull(taps.link.value)
    }

    /** Касание без идентификатора и кампании: на сервер ничего, места нет. */
    @Test
    fun tapWithoutFieldsOpensApp() = runTest {
        // Дано: касания над сервером теста.
        val taps = taps()

        // Когда: касание пуша без полей.
        taps.opened(PushTap.of(send = null, campaign = null, link = null))

        // Тогда: на сервер ничего; приложение просто открыто.
        assertTrue(backend.opened.isEmpty())
        assertNull(taps.link.value)
    }

    /** Ссылка `inly://translator`: место ждёт корень, на сервер ничего не уходит. */
    @Test
    fun urlLinkOnlyWaitsForRoot() = runTest {
        // Дано: касания над сервером теста.
        val taps = taps()

        // Когда: пришла ссылка.
        taps.openLink(PushLink.TRANSLATOR)

        // Тогда: место есть, пуша не было.
        assertEquals(PushLink.TRANSLATOR, taps.link.value)
        assertTrue(backend.opened.isEmpty())
    }

    /** Касания над сервером теста; отметка открытия выполняется сразу (без ожидания планировщика). */
    private fun TestScope.taps(): BackendPushTaps = BackendPushTaps(
        backend = backend,
        scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)),
    )

    /** Значения тестов. */
    private companion object {
        /** Идентификатор отправки (UUID сервера). */
        const val SEND = "6f1c2b3a-4d5e-4f60-8a9b-0c1d2e3f4a5b"
    }
}
