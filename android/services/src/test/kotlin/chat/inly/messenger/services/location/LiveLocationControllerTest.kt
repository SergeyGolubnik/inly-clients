/*
 * LiveLocationControllerTest.kt
 * Inly Android · Services · Тесты
 *
 * Что делает: проверяет трансляцию: начало, частоту точек, остановку по кнопке, сроку, удалению, выходу и отзыву
 * разрешения, потерю сети и перезапуск.
 * Зачем: передача места не должна продолжаться ни секундой дольше обещанного (C-0118, ADR-105).
 * Связи: LiveLocationController, MessagesRig.
 */

package chat.inly.messenger.services.location

import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.messages.MessageFailure
import chat.inly.messenger.services.messages.MessagesRig
import chat.inly.messenger.services.messages.finishOverdue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Правила трансляции. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveLocationControllerTest {
    /** Папка истории и журнала. */
    @get:Rule
    val folder = TemporaryFolder()
    private val dispatcher = StandardTestDispatcher()
    private val rig by lazy { MessagesRig(folder.root, dispatcher) }
    private val source = Source()
    private val audience = MutableStateFlow(LiveAudience({ true }, { setOf("anna") }))
    private val journal by lazy { FileLiveJournal(folder.root.resolve("live.json")) }
    private val live by lazy { controller() }

    /** Тест с остановкой фоновых задач до выхода: таймеры сервиса бесконечны, runTest ждал бы их вечно. */
    private fun check(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        try {
            body()
        } finally {
            rig.close()
        }
    }

    /** Точка уходит при заметном сдвиге не чаще 15 секунд, без движения — раз в две минуты. */
    @Test
    fun sendsOnlyWhatIsUseful() = check {
        begin()
        move(seconds = 5, latitude = 1.01)
        assertTrue(rig.backend.locations.isEmpty())
        move(seconds = 15, latitude = 1.02)
        assertEquals(1.02, rig.backend.locations.single().location.latitude)
        assertEquals(setOf("anna"), rig.backend.locations.single().members)
        move(seconds = 30, latitude = 1.02001)
        assertEquals(1, rig.backend.locations.size)
        move(seconds = 120, latitude = 1.02001)
        assertEquals(2, rig.backend.locations.size)
        assertEquals(1.02001, place()?.latitude)
    }

    /** «Остановить» выключает геолокацию, стирает точку и сообщает собеседникам; без сети — позже. */
    @Test
    fun stopIsFinalEvenOffline() = check {
        begin()
        rig.backend.actionFailure = BackendError.Network
        live.stop(share().clientId)
        runCurrent()
        assertTrue(live.running.value.isEmpty())
        assertFalse(source.active)
        assertEquals(false, place()?.hasPoint)
        assertTrue(journal.read().single().stopped)
        // Процесс перезапущен, сеть вернулась.
        rig.backend.actionFailure = null
        rig.backend.locations.clear()
        val next = controller()
        next.onForeground()
        runCurrent()
        assertTrue(rig.backend.locations.first().location.ended)
        assertFalse(rig.backend.locations.first().location.hasPoint)
        assertTrue(journal.read().isEmpty())
    }

    /** Срок, удаление сообщения, выход из группы и отзыв разрешения прекращают передачу. */
    @Test
    fun everyReasonStops() = check {
        begin()
        rig.clock.seconds += MINUTES_15
        rig.store.finishOverdue(rig.clock.seconds)
        ended()
        begin()
        rig.store.edit(GROUP) { list -> list.filterNot { it.matches(share().clientId) } }
        ended()
        begin()
        audience.value = LiveAudience({ false }, { null })
        ended()
        audience.value = LiveAudience({ true }, { setOf("anna") })
        begin()
        source.access = LocationAccess.NONE
        live.onForeground()
        ended()
    }

    /** Отказ сервера навсегда завершает трансляцию, временный — нет. */
    @Test
    fun refusalEndsNetworkDoesNot() = check {
        begin()
        rig.backend.actionFailure = BackendError.Network
        move(seconds = 20, latitude = 1.1)
        assertEquals(1, live.running.value.size)
        rig.backend.actionFailure = null
        move(seconds = 20, latitude = 1.1)
        assertEquals(1.1, place()?.latitude)
        rig.backend.actionFailure = BackendError.Http(404, null, "gone")
        move(seconds = 20, latitude = 1.2)
        ended()
    }

    /** Перезапуск: до открытия приложения точки не берём, после — продолжаем до прежнего срока. */
    @Test
    fun resumesOnlyFromTheScreen() = check {
        begin()
        val until = share().until
        val next = controller()
        runCurrent()
        assertTrue(next.running.value.isEmpty())
        next.onForeground()
        runCurrent()
        assertEquals(until, next.running.value.single().until)
        assertFalse("1.0" in folder.root.resolve("live.json").readText())
    }

    /** Начало ждёт сети и уходит с остатком срока; просроченное не уходит. */
    @Test
    fun queuedStartKeepsTheDeadline() = check {
        rig.backend.sendFailure = BackendError.Network
        assertEquals(MessageFailure.NETWORK, live.start(GROUP, "Live", FIX, MINUTES_15))
        rig.clock.seconds += 300
        rig.backend.sendFailure = null
        rig.sender.resendPending()
        assertEquals(600, rig.backend.sent.last().location?.liveSeconds)
        rig.backend.sendFailure = BackendError.Network
        live.start("other", "Live", FIX, MINUTES_15)
        val count = rig.backend.sent.size
        rig.clock.seconds += MINUTES_15
        rig.backend.sendFailure = null
        rig.sender.resendPending()
        assertEquals(count, rig.backend.sent.size)
        assertEquals(MessageFailure.REJECTED, live.start(GROUP, "Live", FIX, seconds = 86_400))
    }

    /** Разовая точка ничего не продолжает, стирание данных забывает трансляции. */
    @Test
    fun singlePointAndErase() = check {
        assertNull(live.send(GROUP, "Point", FIX))
        runCurrent()
        assertTrue(live.running.value.isEmpty() && !source.active)
        begin()
        rig.store.eraseAll()
        runCurrent()
        assertTrue(journal.read().isEmpty() && !source.active)
    }

    private fun controller() = LiveLocationController(rig.parts, rig.service, source, journal, audience, rig.scope)

    private suspend fun TestScope.begin() {
        source.access = LocationAccess.PRECISE
        rig.backend.actionFailure = null
        rig.backend.locations.clear()
        assertNull(live.start(GROUP, "Live", FIX.copy(at = rig.clock.seconds), MINUTES_15))
        runCurrent()
        assertTrue(source.active)
        assertEquals("server-${share().clientId}", share().messageId)
    }

    private fun TestScope.ended() {
        runCurrent()
        assertTrue(live.running.value.isEmpty())
        assertFalse(source.active)
        assertTrue(rig.store.messages(GROUP).none { it.location?.hasPoint == true })
        assertTrue(journal.read().isEmpty())
    }

    private fun TestScope.move(seconds: Long, latitude: Double) {
        rig.clock.seconds += seconds
        source.points.tryEmit(LocationFix(latitude, 1.0, 10, rig.clock.seconds))
        runCurrent()
    }

    private fun share(): LiveShare = live.running.value.single()

    private fun place() = rig.store.messages(GROUP).last().location

    /** Управляемый источник точек. */
    private class Source : LocationSource {
        val points = MutableSharedFlow<LocationFix?>(extraBufferCapacity = 8)
        var access = LocationAccess.PRECISE
        var active = false

        override fun access() = access

        override fun isEnabled() = true

        override fun fixes(intervalMillis: Long): Flow<LocationFix> =
            points.filterNotNull().map { it }.onStart { active = true }.onCompletion { active = false }
    }

    private companion object {
        const val GROUP = "g:family"
        const val MINUTES_15 = 900
        val FIX = LocationFix(1.0, 1.0, 10, 0)
    }
}
