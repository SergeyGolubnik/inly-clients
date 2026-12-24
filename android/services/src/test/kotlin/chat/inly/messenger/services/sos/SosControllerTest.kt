/*
 * SosControllerTest.kt
 * Inly Android · Services · Тесты
 *
 * Что делает: проверяет SOS: отсчёт и отмену, получателей, точку следом, отсутствие сети, отбой и перезапуск.
 * Зачем: случайный или устаревший SOS пугает близких, а потерянный опасен (C-0117, ADR-108).
 * Связи: SosController, MessagesRig.
 */

package chat.inly.messenger.services.sos

import chat.inly.messenger.models.messages.SosKind
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.location.LiveLocationController
import chat.inly.messenger.services.location.LocationAccess
import chat.inly.messenger.services.location.LocationFix
import chat.inly.messenger.services.location.LocationSource
import chat.inly.messenger.services.messages.MessagesRig
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Правила SOS. */
@OptIn(ExperimentalCoroutinesApi::class)
class SosControllerTest {
    /** Папка истории. */
    @get:Rule
    val folder = TemporaryFolder()
    private val dispatcher = StandardTestDispatcher()
    private val rig by lazy { MessagesRig(folder.root, dispatcher) }
    private val store = Memory()
    private val source = Source()
    private val allowed = MutableStateFlow<Set<String>?>(setOf("anna", "mike"))
    private val sos by lazy { controller() }

    private fun check(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        try {
            body()
        } finally {
            rig.close()
        }
    }

    /** До конца отсчёта в очереди пусто; отмена не оставляет следов. */
    @Test
    fun cancelLeavesNothing() = check {
        choose("anna")
        sos.arm(TEXTS, SECONDS)
        advanceTimeBy(4_900)
        assertEquals(1, sos.state.value.secondsLeft)
        assertTrue(rig.store.messages("anna").isEmpty())
        sos.disarm()
        advanceTimeBy(60_000)
        assertNull(sos.state.value.secondsLeft)
        assertNull(sos.state.value.alert)
        assertTrue(rig.backend.sent.isEmpty() && rig.store.messages("anna").isEmpty())
    }

    /** Каждому своё сообщение с одним номером; второй SOS поверх идущего не начинается. */
    @Test
    fun everyoneGetsOwnMessage() = check {
        choose("anna", "mike")
        fire()
        sos.arm(TEXTS, SECONDS)
        advanceTimeBy(10_000)
        assertEquals(setOf("anna", "mike"), rig.backend.sent.map { it.contactId }.toSet())
        assertEquals(2, rig.backend.sent.size)
        assertEquals(1, rig.backend.sent.mapNotNull { it.sos?.id }.toSet().size)
        assertTrue(rig.backend.sent.all { it.sos?.kind == SosKind.ON && it.text.orEmpty().startsWith("SOS · ") })
        assertEquals(listOf(SosStatus.SENT, SosStatus.SENT), statuses())
        assertEquals(SosPlace.NONE, sos.state.value.alert?.place)
    }

    /** Заблокированный и удалённый контакт SOS не получает, больше десяти выбрать нельзя. */
    @Test
    fun onlyKnownPeopleUpToTen() = check {
        allowed.value = (1..12).map { "p$it" }.toSet()
        choose(*(1..12).map { "p$it" }.toTypedArray())
        assertEquals((1..10).map { "p$it" }, sos.state.value.people)
        allowed.value = setOf("p1")
        runCurrent()
        fire()
        assertEquals(listOf("p1"), rig.backend.sent.map { it.contactId })
        allowed.value = emptySet()
        sos.standDown("OK")
        runCurrent()
        sos.finish()
        runCurrent()
        sos.arm(TEXTS, SECONDS)
        assertNull(sos.state.value.secondsLeft)
    }

    /** SOS уходит сразу, точка — отдельным сообщением, когда нашлась. */
    @Test
    fun placeFollowsAndNeverDelays() = check {
        choose("anna")
        sos.setWithPlace(true)
        runCurrent()
        fire()
        assertEquals(listOf(true), rig.backend.sent.map { it.sos != null })
        assertEquals(SosPlace.SEARCHING, sos.state.value.alert?.place)
        source.points.emit(FIX)
        runCurrent()
        assertEquals(FIX.latitude, rig.backend.sent.last().location?.latitude)
        assertNull(rig.backend.sent.last().sos)
        assertEquals(SosPlace.ADDED, sos.state.value.alert?.place)
    }

    /** Точки нет за полминуты, нет разрешения, отбой раньше точки — SOS без неё. */
    @Test
    fun placeCanBeMissing() = check {
        choose("anna")
        sos.setWithPlace(true)
        runCurrent()
        fire()
        advanceTimeBy(31_000)
        assertEquals(SosPlace.MISSING, sos.state.value.alert?.place)
        again()
        source.access = LocationAccess.NONE
        fire()
        assertEquals(SosPlace.MISSING, sos.state.value.alert?.place)
        again()
        source.access = LocationAccess.PRECISE
        fire()
        sos.standDown("OK")
        runCurrent()
        source.points.emit(FIX)
        advanceTimeBy(31_000)
        assertTrue(rig.backend.sent.none { it.location != null })
    }

    /** Выключенная кнопка не трогает выбранных людей и переживает перезапуск. */
    @Test
    fun hiddenButtonKeepsPeople() = check {
        choose("anna")
        assertTrue(sos.state.value.button)
        sos.setButton(false)
        runCurrent()
        val next = controller()
        runCurrent()
        assertFalse(next.state.value.button)
        assertEquals(listOf("anna"), next.state.value.people)
    }

    /** Трансляция начинается каждому после SOS вместо точки и кончается с отбоем, даже после перезапуска. */
    @Test
    fun liveStartsAfterSosAndStopsWithIt() = check {
        choose("anna", "mike")
        sos.setLive(true)
        runCurrent()
        fire()
        assertEquals(2, rig.backend.sent.size)
        assertTrue(started.isEmpty())
        source.points.emit(FIX)
        runCurrent()
        assertEquals(setOf("anna", "mike"), started.toSet())
        assertTrue(rig.backend.sent.none { it.location != null })
        assertEquals(SosPlace.LIVE, sos.state.value.alert?.place)
        assertTrue(stopped.isEmpty())
        val next = controller()
        runCurrent()
        next.standDown("OK")
        runCurrent()
        assertEquals(setOf("live-anna", "live-mike"), stopped)
    }

    /** Отбой раньше первой точки: трансляция не начинается. */
    @Test
    fun liveIsCancelledByStandDown() = check {
        choose("anna")
        sos.setLive(true)
        runCurrent()
        fire()
        sos.standDown("OK")
        runCurrent()
        source.points.emit(FIX)
        advanceTimeBy(31_000)
        assertTrue(started.isEmpty())
    }

    /** Нет сети: статус честный, повтор уходит тем же сообщением. */
    @Test
    fun offlineIsHonest() = check {
        choose("anna")
        rig.backend.sendFailure = BackendError.Network
        fire()
        assertEquals(listOf(SosStatus.WAITING), statuses())
        assertTrue(sos.state.value.alert?.isOffline == true)
        rig.backend.sendFailure = null
        val key = rig.store.messages("anna").single().id
        sos.retry()
        runCurrent()
        assertEquals(listOf(SosStatus.SENT), statuses())
        assertEquals(1, rig.store.messages("anna").size)
        assertEquals(key, rig.backend.sent.last().clientId)
    }

    /** Отбой без сети: неотправленные SOS и точка исчезают, уходит только отбой. */
    @Test
    fun standDownDropsUnsent() = check {
        choose("anna")
        sos.setWithPlace(true)
        runCurrent()
        rig.backend.sendFailure = BackendError.Network
        fire()
        source.points.emit(FIX)
        runCurrent()
        assertEquals(2, rig.store.messages("anna").size)
        sos.standDown("OK")
        runCurrent()
        assertEquals(SosKind.OFF, rig.store.messages("anna").single().sos?.kind)
        rig.backend.sendFailure = null
        rig.backend.sent.clear()
        rig.sender.resendPending()
        runCurrent()
        assertEquals(listOf(SosKind.OFF), rig.backend.sent.map { it.sos?.kind })
        assertEquals(listOf(SosStatus.SENT), statuses())
        sos.finish()
        runCurrent()
        assertNull(sos.state.value.alert)
    }

    /** Приложение перезапущено: идущий SOS виден, отбой находит всех и тот же номер. */
    @Test
    fun restartKeepsAlert() = check {
        choose("anna", "mike")
        fire()
        val number = sos.state.value.alert?.id
        val next = controller()
        runCurrent()
        assertFalse(next.state.value.alert?.ended != false)
        next.standDown("OK")
        runCurrent()
        val off = rig.backend.sent.filter { it.sos?.kind == SosKind.OFF }
        assertEquals(setOf("anna", "mike"), off.map { it.contactId }.toSet())
        assertEquals(setOf(number), off.map { it.sos?.id }.toSet())
    }

    /** Кому и какие трансляции начаты и остановлены. */
    private val started = mutableListOf<String>()
    private val stopped = mutableSetOf<String>()

    private fun controller() = SosController(
        messages = SosMessages(
            chats = rig.store.chats,
            send = { id, text, mark -> rig.service.sendSos(text, id, mark) },
            sendPlace = { id, text, fix, onQueued ->
                rig.service.sendLocation(text, id, LiveLocationController.point(fix), onQueued)
            },
            startLive = { id, _, _, onQueued ->
                started += id
                onQueued("live-$id")
                null
            },
            stopLive = { stopped += it },
            retry = rig.service::retry,
            remove = rig.service::deleteForMe,
        ),
        store = store,
        source = source,
        allowed = allowed,
        scope = rig.scope,
        now = { NOW },
    )

    private fun TestScope.choose(vararg ids: String) {
        ids.forEach { sos.choose(it, true) }
        runCurrent()
    }

    /** Полный отсчёт. */
    private fun TestScope.fire() {
        sos.arm(TEXTS, SECONDS)
        advanceTimeBy(SECONDS * 1_000L)
        runCurrent()
    }

    /** Закрыть законченный SOS. */
    private fun TestScope.again() {
        sos.standDown("OK")
        runCurrent()
        sos.finish()
        runCurrent()
    }

    private fun statuses() = sos.state.value.alert?.rows?.map { it.status }

    /** Настройки в памяти. */
    private class Memory : SosStore {
        override val saved = MutableStateFlow(SavedSos())

        override suspend fun change(transform: (SavedSos) -> SavedSos) {
            saved.value = transform(saved.value)
        }
    }

    /** Управляемый источник точек. */
    private class Source : LocationSource {
        val points = MutableSharedFlow<LocationFix?>()
        var access = LocationAccess.PRECISE

        override fun access() = access

        override fun isEnabled() = true

        override fun fixes(intervalMillis: Long): Flow<LocationFix> = points.filterNotNull()
    }

    private companion object {
        const val SECONDS = SosService.COUNTDOWN
        const val NOW = 1_798_000_000L
        val TEXTS = SosTexts("SOS", "Place", "Live")
        val FIX = LocationFix(52.5, 13.4, 10, NOW)
    }
}
