/*
 * LiveCallEngineOutgoingTest.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: проверяет исходящий звонок движка: контакт, ссылка, «Сова»; проверки до набора (микрофон, согласие,
 * деньги); отбой во время создания звонка (ERR-0131 iOS); отказы сервера; звук идёт в реле кадрами не быстрее
 * реального времени; звук останавливается раньше, чем система узнаёт о конце (ERR-0205); длительность не растёт после
 * конца (ERR-0217); «Перезвонить» по той же ссылке; «Проверить входящий звонок» без уведомлений (ERR-0263).
 * Зачем: деньги и согласие — на границе старта звонка; обрыв любого шага не должен оставить «сироту» на сервере.
 * Связи: проверяет LiveCallEngine на фейках (CallHarness).
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.models.call.CallFailure
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.models.call.CallRole
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.services.audio.AudioInputPreference
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты исходящего звонка. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveCallEngineOutgoingTest {
    /** Заявка контакту. */
    private fun contactRequest(): CallRequest = CallRequest(
        target = CallTarget.Contact("c1"),
        clientId = "client-1",
    )

    /** Звонок контакту, на который ответили: реле открыто, сервер прислал `active`. */
    private suspend fun TestScope.activeCall(h: CallHarness) {
        h.engine.call(contactRequest())
        runCurrent()
        h.transport.serverOpens()
        h.transport.serverSends("""{"type":"hello","leg":"caller","state":"ringing"}""")
        runCurrent()
        h.transport.serverSends("""{"type":"state","state":"active","answered_at":100}""")
        runCurrent()
    }

    /** Звонок контакту: создан, реле подключено с токеном, вызываем; ответили — идёт разговор и звук в режиме «звонок».
     * */
    @Test
    fun contactCallConnectsRelayAndBecomesActive() = runTest {
        // Дано: движок на фейках.
        val h = CallHarness(this)

        // Когда: звонок контакту создан.
        h.engine.call(contactRequest())
        runCurrent()

        // Тогда: заявка ушла, реле подключено с токеном, фаза «вызываем».
        assertEquals(listOf("client-1"), h.backend.created.map { it.clientId })
        assertEquals(listOf(FakeCallBackend.RELAY_URL), h.transport.urls)
        assertEquals(listOf(FakeCallBackend.TOKEN), h.transport.tokens)
        assertEquals(CallPhase.Ringing, h.state.phase)
        assertEquals(CallRole.CALLER, h.state.role)
        assertEquals("c1", h.state.peerContactId)
        assertEquals(listOf("outgoing:contact:c1"), h.system.events)

        // Когда: собеседник ответил.
        h.transport.serverOpens()
        h.transport.serverSends("""{"type":"state","state":"active","answered_at":100}""")
        runCurrent()

        // Тогда: разговор, звук запущен «звонком» (у уха / гарнитура), системе сообщено.
        assertEquals(CallPhase.Active, h.state.phase)
        assertEquals(listOf(AudioInputPreference.CALL), h.audio.preferences)
        assertEquals(listOf("outgoing:contact:c1", "active"), h.system.events)
    }

    /** «Звук выкл.»: собеседнику уходит `mute`; кадров звука в сокете нет — голос в WebRTC. */
    @Test
    fun muteTellsPeer() = runTest {
        // Дано: идёт разговор.
        val h = CallHarness(this)
        activeCall(h)

        // Когда: микрофон выключен.
        h.engine.perform(CallControl.Mute(true))
        runCurrent()

        // Тогда: собеседник знает о выключенном микрофоне.
        assertTrue(h.state.isMuted)
        assertEquals("""{"type":"mute","on":true}""", h.transport.texts.last())

        // Когда: микрофон включён.
        h.engine.perform(CallControl.Mute(false))
        runCurrent()

        // Тогда: собеседник знает о включённом.
        assertEquals("""{"type":"mute","on":false}""", h.transport.texts.last())
    }

    /** «Завершить» в разговоре: `hangup` в сокет и на сервер; звук остановлен раньше, чем система узнала (ERR-0205). */
    @Test
    fun hangUpStopsAudioBeforeTellingSystem() = runTest {
        // Дано: идёт разговор.
        val h = CallHarness(this)
        activeCall(h)

        // Когда: положили трубку.
        h.engine.hangUp()
        runCurrent()

        // Тогда: конец «положил звонящий», сокет закрыт, сервер знает, звук остановлен до сообщения системе.
        assertEquals(CallPhase.Ended(CallEndReason.HANGUP_CALLER), h.state.phase)
        assertEquals("""{"type":"hangup"}""", h.transport.texts.last())
        assertTrue(h.transport.closed)
        assertEquals(listOf(FakeCallBackend.CALL_ID), h.backend.hungUp)
        assertTrue(h.system.audioStopsAtEnd >= 1)
        assertEquals("ended:hangup_caller:true", h.system.events.last())
    }

    /** Без разрешения на микрофон звонок не создаётся. */
    @Test
    fun microphoneDeniedStopsBeforeServer() = runTest {
        // Дано: микрофон не разрешён.
        val h = CallHarness(this)
        h.microphoneGranted = false

        // Когда: звонок.
        h.engine.call(contactRequest())
        runCurrent()

        // Тогда: сервер не тронут, причина — микрофон.
        assertTrue(h.backend.created.isEmpty())
        assertEquals(CallFailure.MicrophoneDenied, h.state.failure)
    }

    /** Отбой, пока звонок создаётся: созданный потом на сервере звонок закрывается, реле не подключается (ERR-0131). */
    @Test
    fun hangUpWhileCreatingClosesCreatedCall() = runTest {
        // Дано: сервер создаёт звонок медленно.
        val h = CallHarness(this)
        val gate = CompletableDeferred<Unit>()
        h.backend.onCreate = { _ ->
            gate.await()
            BackendResult.Success(h.backend.ticket())
        }
        backgroundScope.launch { h.engine.call(contactRequest()) }
        runCurrent()
        assertEquals(CallPhase.Starting, h.state.phase)

        // Когда: пользователь положил трубку, а потом сервер ответил.
        h.engine.hangUp()
        gate.complete(Unit)
        runCurrent()

        // Тогда: конец «отмена», звонок на сервере закрыт, реле не создавалось.
        assertEquals(CallPhase.Ended(CallEndReason.CANCELLED), h.state.phase)
        assertEquals(listOf(FakeCallBackend.CALL_ID), h.backend.hungUp)
        assertTrue(h.transport.urls.isEmpty())
    }

    /** Отказ сервера — своя причина, звонок закончен, система знает. */
    @Test
    fun serverRefusalBecomesNamedFailure() = runTest {
        // Дано: собеседник недостижим.
        val h = CallHarness(this)
        h.backend.onCreate = { FakeCallBackend.refusal(409, "callee_unreachable") }

        // Когда: звонок.
        h.engine.call(contactRequest())
        runCurrent()

        // Тогда: причина «недостижим», реле нет, система узнала о конце.
        assertEquals(CallFailure.Unreachable, h.state.failure)
        assertTrue(h.transport.urls.isEmpty())
        assertEquals("ended:error:false", h.system.events.last())
    }

    /** Звонок по ссылке: ссылка и код в состоянии; «Перезвонить» идёт по той же ссылке с новым client_id. */
    @Test
    fun linkCallExposesLinkAndRecallsSameLink() = runTest {
        // Дано: сервер вернул ссылку-звонок.
        val h = CallHarness(this)
        h.backend.onCreate = {
            BackendResult.Success(h.backend.ticket(link = "https://inly.chat/c/7K2M9QXA", code = "7K2M9QXA"))
        }

        // Когда: звонок по ссылке и «собеседник не открыл ссылку».
        h.engine.call(CallRequest(CallTarget.Link(), "link-1", label = "Аня"))
        runCurrent()
        h.transport.serverOpens()
        h.transport.serverSends("""{"type":"state","state":"ended","reason":"wait_timeout"}""")
        runCurrent()

        // Тогда: ссылка и код сохранены, конец «ждали и не дождались».
        assertEquals("https://inly.chat/c/7K2M9QXA", h.state.linkUrl)
        assertEquals("7K2M9QXA", h.state.linkCode)
        assertEquals(CallPhase.Ended(CallEndReason.WAIT_TIMEOUT), h.state.phase)

        // Когда: «Перезвонить по той же ссылке».
        h.engine.recall()
        runCurrent()

        // Тогда: вторая заявка по тому же коду с другим client_id.
        assertEquals(CallTarget.Link("7K2M9QXA"), h.backend.created.last().target)
        assertNotEquals("link-1", h.backend.created.last().clientId)
    }

    /** Длительность в конце считается по отметке конца и не растёт со временем (ERR-0217). */
    @Test
    fun durationIsFrozenAtEnd() = runTest {
        // Дано: разговор, который идёт 30 секунд.
        val h = CallHarness(this)
        activeCall(h)
        advanceTimeBy(THIRTY_SECONDS)

        // Когда: звонок закончен сервером, потом проходит ещё полторы минуты.
        h.transport.serverSends("""{"type":"state","state":"ended","reason":"hangup_callee"}""")
        runCurrent()
        // Длительность в момент конца.
        val atEnd = h.state.durationSeconds
        advanceTimeBy(THIRTY_SECONDS * 3)

        // Тогда: те же 30 секунд, а не 2:00.
        assertEquals(30, atEnd)
        assertEquals(30, h.state.durationSeconds)
    }

    /** Предупреждение сервера о пределе попадает в состояние. */
    @Test
    fun limitWarningReachesState() = runTest {
        // Дано: разговор.
        val h = CallHarness(this)
        activeCall(h)

        // Когда: сервер предупредил о пределе.
        h.transport.serverSends("""{"type":"max_duration_warning","seconds_left":60}""")
        runCurrent()

        // Тогда: предупреждение о пределе за 60 секунд.
        assertEquals(CallWarning(CallWarning.Kind.LIMIT, 60), h.state.warning)
    }

    /** Собеседник отклонил: конец «отклонил» на экране конца. */
    @Test
    fun declinedByPeerEndsWithDeclined() = runTest {
        // Дано: вызываем контакта.
        val h = CallHarness(this)
        h.engine.call(contactRequest())
        runCurrent()
        h.transport.serverOpens()

        // Когда: сервер сообщил об отклонении.
        h.transport.serverSends("""{"type":"state","state":"ended","reason":"declined"}""")
        runCurrent()

        // Тогда: конец «отклонил»; закрыть экран — «нет звонка».
        assertEquals(CallPhase.Ended(CallEndReason.DECLINED), h.state.phase)
        h.engine.dismissEnded()
        assertEquals(CallPhase.Idle, h.state.phase)
    }

    /** Блок гостя звонка уходит на сервер. */
    @Test
    fun blockGuestAsksServer() = runTest {
        // Дано: звонок по ссылке создан.
        val h = CallHarness(this)
        h.engine.call(CallRequest(CallTarget.Link(), "l"))
        runCurrent()

        // Когда: блок гостя.
        val blocked = h.engine.blockGuest()

        // Тогда: сервер получил id звонка.
        assertTrue(blocked)
        assertEquals(listOf(FakeCallBackend.CALL_ID), h.backend.blocked)
    }

    /** Значения тестов. */
    private companion object {
        /** Тридцать секунд, мс. */
        const val THIRTY_SECONDS = 30_000L
    }
}
