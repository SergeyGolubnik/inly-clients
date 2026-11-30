/*
 * LiveCallEngineIncomingTest.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: проверяет входящий звонок движка: пуш → экран ответа и системный вызов, «Ответить», «Отклонить»,
 * «занято» во время другого звонка, звонящий передумал (опрос сервера), отбой в момент ответа (ERR-0268 iOS),
 * микрофон запрещён, ответ по ссылке, входящий сотовый (удержание и возврат), кнопки системы (экран блокировки,
 * гарнитура).
 * Зачем: входящий — главный сценарий «звонок при закрытом приложении»: ни один отбой не должен оставить звонящего на
 * гудках, а отвечающий не платит.
 * Связи: проверяет LiveCallEngine и CallSystemEvents на фейках (CallHarness).
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.models.call.CallFailure
import chat.inly.messenger.models.call.CallIncoming
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.models.call.CallRole
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.services.audio.AudioInterruption
import chat.inly.messenger.services.audio.AudioPipelineEvent
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты входящего звонка. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveCallEngineIncomingTest {
    /** Входящий от контакта c1 без перевода. */
    private val incoming = CallIncoming(callId = FakeCallBackend.CALL_ID, contactId = "c1")

    /** Пуш → экран ответа: фаза «входящий звонит», имя из метки, системе показан вызов с ключом звонка. */
    @Test
    fun pushShowsIncomingToAppAndSystem() = runTest {
        // Дано: телефон свободен.
        val h = CallHarness(this)

        // Когда: пришёл пуш звонка.
        h.engine.receiveIncoming(incoming)
        runCurrent()

        // Тогда: входящий звонит; системе — вызов от контакта; сервер ещё не тронут.
        assertEquals(CallPhase.Incoming, h.state.phase)
        assertEquals(CallRole.CALLEE, h.state.role)
        assertEquals("c1", h.state.peerContactId)
        assertEquals(listOf("incoming:contact:c1"), h.system.events)
        assertEquals(FakeCallBackend.CALL_ID, h.system.lastKey)
        assertTrue(h.backend.answered.isEmpty())
    }

    /** Звонок «Совы»: пуш с caller=sova — звонок помечен тестовым (эхо на сервере). */
    @Test
    fun sovaTestRingIsMarkedAsTest() = runTest {
        // Дано: движок.
        val h = CallHarness(this)

        // Когда: пришёл пуш «Совы».
        h.engine.receiveIncoming(CallIncoming(FakeCallBackend.CALL_ID, caller = CallIncoming.Caller.SOVA))
        runCurrent()

        // Тогда: звонок помечен тестовым.
        assertTrue(h.state.isTest)
    }

    /** «Ответить»: ответ серверу, реле, затем разговор; звук в режиме «звонок». */
    @Test
    fun answerConnectsRelayAndTalks() = runTest {
        // Дано: входящий звонит.
        val h = CallHarness(this)
        h.engine.receiveIncoming(incoming)
        runCurrent()

        // Когда: ответили, сервер подтвердил разговор.
        val answered = h.engine.answerIncoming()
        runCurrent()
        h.transport.serverOpens()
        h.transport.serverSends("""{"type":"state","state":"active","answered_at":100}""")
        runCurrent()

        // Тогда: ответ на сервере, реле на адресе из ответа, разговор, звук запущен.
        assertTrue(answered)
        assertEquals(listOf(FakeCallBackend.CALL_ID), h.backend.answered)
        assertEquals(listOf(FakeCallBackend.RELAY_URL), h.transport.urls)
        assertEquals(CallPhase.Active, h.state.phase)
        assertEquals(1, h.audio.startCount)
    }

    /** «Отклонить»: сервер получает decline; входящий без ответа не оставляет экрана конца. */
    @Test
    fun declineTellsServerAndLeavesNoEndedScreen() = runTest {
        // Дано: входящий звонит.
        val h = CallHarness(this)
        h.engine.receiveIncoming(incoming)
        runCurrent()

        // Когда: отклонили.
        h.engine.hangUp()
        runCurrent()

        // Тогда: decline на сервере, экрана конца нет, система узнала.
        assertEquals(listOf(FakeCallBackend.CALL_ID), h.backend.declined)
        assertEquals(CallPhase.Idle, h.state.phase)
        assertEquals("ended:declined:true", h.system.events.last())
    }

    /** Входящий во время другого звонка — «занято»: сервер получает decline, экран звонка не меняется. */
    @Test
    fun incomingDuringCallIsBusy() = runTest {
        // Дано: идёт исходящий звонок.
        val h = CallHarness(this)
        h.engine.call(CallRequest(CallTarget.Contact("c9"), "out"))
        runCurrent()
        // Состояние до входящего.
        val before = h.state

        // Когда: пришёл пуш входящего.
        h.engine.receiveIncoming(incoming.copy(callId = "1b8f3c1a-2d4e-4f60-9a7b-8c9d0e1f2a3b"))
        runCurrent()

        // Тогда: звонящему «занято», наш звонок не тронут.
        assertEquals(listOf("1b8f3c1a-2d4e-4f60-9a7b-8c9d0e1f2a3b"), h.backend.declined)
        assertEquals(before, h.state)
    }

    /** Звонящий передумал, пока звонит: опрос сервера раз в 2 с кончает входящий как пропущенный. */
    @Test
    fun pollingEndsIncomingWhenCallerGivesUp() = runTest {
        // Дано: входящий звонит; сервер скажет «закончено».
        val h = CallHarness(this)
        h.backend.onState = { BackendResult.Success(CallServerState(state = "ended", reason = "cancelled")) }
        h.engine.receiveIncoming(incoming)
        runCurrent()

        // Когда: проходит больше 2 секунд.
        advanceTimeBy(CallTuning.POLL_MILLIS + 1)

        // Тогда: входящий закончен без экрана конца.
        assertEquals(CallPhase.Idle, h.state.phase)
        assertEquals("ended:cancelled:false", h.system.events.last())
    }

    /** Отбой между «Ответить» и ответом сервера: звонок отклоняется сразу, а позднее принятый ответ закрывается
     * (ERR-0268). */
    @Test
    fun hangUpWhileAnswerIsInFlightDeclinesAndClosesLateAnswer() = runTest {
        // Дано: сервер отвечает на «ответить» медленно.
        val h = CallHarness(this)
        val gate = CompletableDeferred<Unit>()
        h.backend.onAnswer = {
            gate.await()
            BackendResult.Success(FakeCallBackend.RELAY_URL)
        }
        h.engine.receiveIncoming(incoming)
        runCurrent()
        backgroundScope.launch { h.engine.answerIncoming() }
        runCurrent()

        // Когда: пользователь положил трубку до ответа сервера.
        h.engine.hangUp()
        runCurrent()
        // Тогда: звонящему сразу decline, экрана конца нет.
        assertEquals(listOf(FakeCallBackend.CALL_ID), h.backend.declined)
        assertEquals(CallPhase.Idle, h.state.phase)

        // Когда: сервер всё же принял ответ.
        gate.complete(Unit)
        runCurrent()
        // Тогда: звонок закрыт и на сервере, реле не подключалось.
        assertEquals(listOf(FakeCallBackend.CALL_ID), h.backend.hungUp)
        assertTrue(h.transport.urls.isEmpty())
    }

    /** Без разрешения на микрофон ответить нельзя: звонок отклоняется, причина названа, экран показывает объяснение. */
    @Test
    fun answeringWithoutMicrophoneDeclinesAndExplains() = runTest {
        // Дано: входящий звонит, микрофон запрещён.
        val h = CallHarness(this)
        h.microphoneGranted = false
        h.engine.receiveIncoming(incoming)
        runCurrent()

        // Когда: ответили.
        val answered = h.engine.answerIncoming()
        runCurrent()

        // Тогда: отклонён на сервере; экран конца с причиной «микрофон».
        assertEquals(false, answered)
        assertEquals(listOf(FakeCallBackend.CALL_ID), h.backend.declined)
        assertEquals(CallFailure.MicrophoneDenied, h.state.failure)
        assertEquals(CallPhase.Ended(CallEndReason.ERROR), h.state.phase)
    }

    /** Ответ по ссылке в приложении: имя звонящего из ссылки, вызов виден системе, ответ серверу. */
    @Test
    fun answerByLinkUsesLinkCallerName() = runTest {
        // Дано: движок.
        val h = CallHarness(this)

        // Когда: ответили на ссылку Ани.
        h.engine.answerByLink(FakeCallBackend.CALL_ID, "Аня")
        runCurrent()

        // Тогда: роль «по ссылке», имя Ани, системе — исходящий с её именем, ответ на сервере.
        assertEquals(CallRole.CALLEE_BY_LINK, h.state.role)
        assertEquals("Аня", h.state.linkCallerName)
        assertEquals(listOf("outgoing:Аня"), h.system.events)
        assertEquals(listOf(FakeCallBackend.CALL_ID), h.backend.answered)
        assertEquals(CallPhase.Ringing, h.state.phase)
    }

    /** Отказ сервера при ответе по ссылке — экран конца с причиной (ссылка устарела). */
    @Test
    fun answerByLinkRefusalShowsReason() = runTest {
        // Дано: ссылка устарела.
        val h = CallHarness(this)
        h.backend.onAnswer = { FakeCallBackend.refusal(410, "call_ended") }

        // Когда: ответили.
        h.engine.answerByLink(FakeCallBackend.CALL_ID, null)
        runCurrent()

        // Тогда: «звонок уже закончился».
        assertEquals(CallFailure.CallEnded, h.state.failure)
        assertEquals(CallPhase.Ended(CallEndReason.ERROR), h.state.phase)
    }

    /**
     * С5 (F12) · Входящий сотовый во время звонка: звук забрала система — звонок на удержании, собеседник получает
     * `hold`; система вернула звук — `resume` и разговор продолжается.
     */
    @Test
    fun `С5 входящий сотовый ставит на удержание и снимает`() = runTest {
        // Дано: отвеченный входящий звонок.
        val h = CallHarness(this)
        val events = CallSystemEvents(h.engine)
        h.engine.receiveIncoming(incoming)
        runCurrent()
        h.engine.answerIncoming()
        runCurrent()
        h.transport.serverOpens()
        h.transport.serverSends("""{"type":"state","state":"active","answered_at":100}""")
        runCurrent()

        // Когда: во время разговора звук забрал входящий сотовый.
        h.audio.emit(AudioPipelineEvent.Interrupted(AudioInterruption.SYSTEM))
        runCurrent()

        // Тогда: звонок на удержании, собеседнику `hold`, система знает, звук остановлен.
        assertTrue(h.state.isOnHold)
        assertTrue(h.transport.texts.contains("""{"type":"hold"}"""))
        assertEquals("hold:true", h.system.events.last())
        assertEquals(1, h.audio.stopCount)

        // Когда: система вернула звук.
        events.onHold(FakeCallBackend.CALL_ID, false)
        runCurrent()

        // Тогда: удержание снято, собеседнику `resume`, звук снова работает.
        assertFalse(h.state.isOnHold)
        assertTrue(h.transport.texts.contains("""{"type":"resume"}"""))
        assertEquals(2, h.audio.startCount)
    }

    /** Кнопки системы: «Ответить» с экрана блокировки отвечает, «Завершить» завершает, чужой ключ игнорируется. */
    @Test
    fun systemButtonsDriveEngine() = runTest {
        // Дано: входящий звонит, события системы идут через CallSystemEvents.
        val h = CallHarness(this)
        val events = CallSystemEvents(h.engine)
        h.engine.receiveIncoming(incoming)
        runCurrent()

        // Когда: событие чужого вызова.
        events.onAnswer("other-key")
        runCurrent()
        // Тогда: ничего.
        assertTrue(h.backend.answered.isEmpty())

        // Когда: «Ответить» на экране блокировки.
        events.onAnswer(FakeCallBackend.CALL_ID)
        runCurrent()
        // Тогда: ответ принят.
        assertEquals(listOf(FakeCallBackend.CALL_ID), h.backend.answered)

        // Когда: «Завершить» кнопкой гарнитуры.
        events.onDisconnect(FakeCallBackend.CALL_ID)
        runCurrent()
        // Тогда: звонок отменён нашей стороной (разговор не начинался — экрана конца нет).
        assertEquals(CallPhase.Idle, h.state.phase)
        assertEquals("ended:cancelled:true", h.system.events.last())
        assertEquals(listOf(FakeCallBackend.CALL_ID), h.backend.hungUp)
    }

    /** Пуш пропущенного звонка — не входящий: данные разбираются отдельно и экрана не вызывают. */
    @Test
    fun missedCallPushIsNotAnIncomingCall() = runTest {
        // Тогда: пуш пропущенного не превращается в входящий звонок.
        val data = mapOf("inly_kind" to "call_missed", "inly_call_id" to FakeCallBackend.CALL_ID)
        assertEquals(null, CallIncoming.fromData(data))
    }
}
