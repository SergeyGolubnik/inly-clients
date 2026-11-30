/*
 * CallViewModelTest.kt
 * Inly Android · Тесты · Общение
 *
 * Что делает: проверяет экран звонка: стадии (входящий, соединение, ожидание гостя по ссылке, вызов, разговор, связь
 * восстанавливается, конец), имя из метки / «Сова» / имя из ссылки, таймер «3:05», длительность в конце не растёт
 * (ERR-0217 iOS), причины конца и отказы своими текстами (ERR-0214), кнопки конца («Открыть настройки», «Перезвонить
 * по той же ссылке», блок гостя), меню «Звук» и намерения движку.
 * Зачем: экран только вычисляет поверх движка; тексты и кнопки зависят от состояния, а не от случая.
 * Связи: CallViewModel; фейки — FakeCallService, FakeCommunicationService, FakeCommunicationPreferences,
 * FakeAvatarService.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.features.communication.call.CallStage
import chat.inly.messenger.features.communication.call.CallViewModel
import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.models.call.CallFailure
import chat.inly.messenger.models.call.CallIncoming
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.models.call.CallRole
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.services.call.CallControl
import chat.inly.messenger.services.call.CallRoute
import chat.inly.messenger.services.call.CallState
import chat.inly.messenger.services.call.CallWarning
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.testing.FakeAvatarService
import chat.inly.messenger.services.testing.FakeCallService
import chat.inly.messenger.services.testing.FakeCommunicationPreferences
import chat.inly.messenger.services.testing.FakeCommunicationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты ViewModel экрана звонка. */
@OptIn(ExperimentalCoroutinesApi::class)
class CallViewModelTest {
    /** Звонки: состояние задаёт тест. */
    private val calls = FakeCallService()

    /** Контакты. */
    private val communication = FakeCommunicationService()

    /** Метки контактов на телефоне. */
    private val preferences = FakeCommunicationPreferences()

    /** Фото. */
    private val avatars = FakeAvatarService()

    /** Время монотонных часов экрана, мс: тест двигает его вместе с виртуальным временем. */
    private var nowMillis = 0L

    /** Часы экрана. */
    private val clock = object : Clock {
        /** Наносекунды теста. */
        override fun nowNanos(): Long = nowMillis * Clock.NANOS_IN_MILLI
    }

    /** Главный диспетчер — диспетчер теста. */
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Исходящий звонок контакту. */
    private fun outgoing(phase: CallPhase, extra: (CallState) -> CallState = { it }): CallState = extra(
        CallState(
            phase = phase,
            role = CallRole.CALLER,
            serial = 1,
            request = CallRequest(CallTarget.Contact("c1"), "id"),
            peerContactId = "c1",
        ),
    )

    /** Звонков нет — окно закрывается. */
    @Test
    fun idleCallClosesScreen() = runTest {
        assertTrue(collect().uiState.value.isIdle)
    }

    /** Исходящий: соединение, потом вызов; имя — метка контакта, а без метки — «Контакт Inly». */
    @Test
    fun outgoingStagesAndNames() = runTest {
        // Дано: контакт c1 записан как «Мама Анна».
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, labels = mapOf("c1" to "Мама Анна"))
        calls.mutableState.value = outgoing(CallPhase.Starting)
        // ViewModel под проверкой.
        val viewModel = collect()

        // Тогда: соединяемся, имя — метка, инициалы из метки.
        assertEquals(CallStage.CONNECTING, viewModel.uiState.value.stage)
        assertEquals(UiText.Raw("Мама Анна"), viewModel.uiState.value.name)
        assertEquals("МА", viewModel.uiState.value.initials)
        assertEquals(UiText.Res(R.string.call_state_connecting), viewModel.uiState.value.status)

        // Когда: вызываем.
        calls.mutableState.value = outgoing(CallPhase.Ringing)
        runCurrent()

        // Тогда: вызов со статусом «Звоним…».
        assertEquals(CallStage.RINGING, viewModel.uiState.value.stage)
        assertEquals(UiText.Res(R.string.call_state_ringing), viewModel.uiState.value.status)
    }

    /** Без метки — «Контакт Inly»; «Сова» — своё имя. */
    @Test
    fun unnamedContactAndTestCall() = runTest {
        // Дано: контакт без метки.
        calls.mutableState.value = outgoing(CallPhase.Ringing)
        // ViewModel под проверкой.
        val viewModel = collect()
        assertEquals(UiText.Res(R.string.communication_contact_unnamed), viewModel.uiState.value.name)

        // Когда: звонок «Сове».
        calls.mutableState.value = outgoing(CallPhase.Ringing) { it.copy(peerContactId = null, isTest = true) }
        runCurrent()

        // Тогда: имя «Сова (проверка связи)».
        assertEquals(UiText.Res(R.string.communication_testContact_name), viewModel.uiState.value.name)
    }

    /** Звонок по ссылке: пока гость не пришёл — QR и текст «Поделиться»; пришёл — соединение. */
    @Test
    fun linkCallWaitsForGuestWithQrAndShareText() = runTest {
        // Дано: ссылка-звонок, гость ещё не открыл её.
        calls.mutableState.value = CallState(
            phase = CallPhase.Ringing,
            role = CallRole.CALLER,
            serial = 1,
            request = CallRequest(CallTarget.Link(), "id"),
            linkUrl = "https://inly.chat/c/7K2M9QXA",
            linkCode = "7K2M9QXA",
        )
        // ViewModel под проверкой.
        val viewModel = collect()

        // Тогда: ожидание гостя, имя «Гость по ссылке», ссылка и текст «Поделиться».
        val waiting = viewModel.uiState.value
        assertEquals(CallStage.WAITING_FOR_GUEST, waiting.stage)
        assertEquals(UiText.Res(R.string.call_peer_guest), waiting.name)
        assertEquals("https://inly.chat/c/7K2M9QXA", waiting.linkUrl)
        assertEquals(UiText.Res(R.string.invite_share_callText, "https://inly.chat/c/7K2M9QXA"), waiting.shareText)

        // Когда: гость открыл ссылку.
        calls.mutableState.value = calls.mutableState.value.copy(peerConnected = true)
        runCurrent()

        // Тогда: соединяемся.
        assertEquals(CallStage.CONNECTING, viewModel.uiState.value.stage)
    }

    /** Входящий: стадия, имя из метки, подпись «Вам звонят»; ответ по ссылке показывает имя из ссылки. */
    @Test
    fun incomingStageAndLinkCallerName() = runTest {
        // Дано: входящий от контакта c1 с меткой.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, labels = mapOf("c1" to "Аня"))
        calls.mutableState.value = CallState(
            phase = CallPhase.Incoming,
            role = CallRole.CALLEE,
            serial = 1,
            incoming = CallIncoming("id", contactId = "c1"),
            peerContactId = "c1",
        )
        // ViewModel под проверкой.
        val viewModel = collect()

        // Тогда: входящий от Ани.
        assertEquals(CallStage.INCOMING, viewModel.uiState.value.stage)
        assertEquals(UiText.Raw("Аня"), viewModel.uiState.value.name)
        assertEquals(UiText.Res(R.string.call_incoming_plain), viewModel.uiState.value.status)

        // Когда: входящий от незнакомца.
        calls.mutableState.value = CallState(
            phase = CallPhase.Incoming,
            role = CallRole.CALLEE,
            serial = 2,
            incoming = CallIncoming("id"),
        )
        runCurrent()
        // Тогда: «Вам звонят…».
        assertEquals(UiText.Res(R.string.call_incoming_unknownName), viewModel.uiState.value.name)
        assertEquals(UiText.Res(R.string.call_incoming_plain), viewModel.uiState.value.status)

        // Когда: ответ по ссылке Ани.
        calls.mutableState.value = CallState(
            phase = CallPhase.Ringing,
            role = CallRole.CALLEE_BY_LINK,
            serial = 3,
            linkCallerName = "Аня из ссылки",
        )
        runCurrent()
        // Тогда: имя из ссылки, а не «Гость по ссылке».
        assertEquals(UiText.Raw("Аня из ссылки"), viewModel.uiState.value.name)
    }

    /** Разговор: таймер «3:05» идёт от ответа; удержание и предупреждение видны плашками. */
    @Test
    fun activeCallShowsTimerBannersAndWarning() = runTest {
        // Дано: ответили в нулевую секунду, прошло 3 минуты 5 секунд.
        calls.mutableState.value = outgoing(CallPhase.Active) {
            it.copy(
                answeredAtMillis = 0L,
                route = CallRoute.SPEAKER,
                isOnHold = true,
                warning = CallWarning(CallWarning.Kind.LIMIT, 60),
            )
        }
        // ViewModel под проверкой.
        val viewModel = collect()
        nowMillis = (3 * 60 + 5) * 1000L
        advanceTimeBy(TICK)

        // Тогда: «3:05», удержание, предупреждение о скором конце.
        val state = viewModel.uiState.value
        assertEquals(CallStage.ACTIVE, state.stage)
        assertEquals("3:05", state.elapsed)
        assertTrue(state.isOnHold)
        assertEquals(UiText.Res(R.string.call_warning_endsSoon), state.warning)
        assertEquals(CallRoute.SPEAKER, state.route)
    }

    /** Больше часа: «1:03:05». Связь восстанавливается: плашка и стадия. */
    @Test
    fun longCallAndReconnecting() = runTest {
        // Дано: разговор длиннее часа, связь пропала.
        calls.mutableState.value = outgoing(CallPhase.Reconnecting) { it.copy(answeredAtMillis = 0L) }
        // ViewModel под проверкой.
        val viewModel = collect()
        nowMillis = (3600 + 3 * 60 + 5) * 1000L
        advanceTimeBy(TICK)

        // Тогда: «1:03:05» и плашка «Связь восстанавливается».
        assertEquals("1:03:05", viewModel.uiState.value.elapsed)
        assertTrue(viewModel.uiState.value.reconnecting)
        assertEquals(CallStage.RECONNECTING, viewModel.uiState.value.stage)
    }

    /** Конец: длительность считается по отметке конца и не растёт; причина — своими словами. */
    @Test
    fun endedShowsFrozenDurationAndReason() = runTest {
        // Дано: разговор 42 секунды, собеседник положил трубку, потом прошла минута.
        calls.mutableState.value = outgoing(CallPhase.Ended(CallEndReason.HANGUP_CALLEE)) {
            it.copy(answeredAtMillis = 1_000L, endedAtMillis = 43_000L)
        }
        // ViewModel под проверкой.
        val viewModel = collect()
        nowMillis = 120_000L
        advanceTimeBy(TICK)

        // Тогда: 0:42 и перезвонить можно; обычный конец без пояснения.
        val state = viewModel.uiState.value
        assertEquals(UiText.Res(R.string.call_ended_duration, "0:42"), state.duration)
        assertNull(state.endReason)
        assertEquals(UiText.Res(R.string.call_ended_recall), state.recallTitle)
        assertNull(state.elapsed)
    }

    /** Причины конца: «Не ответили», «Отклонил»; для звонка по ссылке — «Перезвонить по той же ссылке». */
    @Test
    fun reasonsAndRecallByLink() = runTest {
        // Дано: контакт не ответил.
        calls.mutableState.value = outgoing(CallPhase.Ended(CallEndReason.RING_TIMEOUT))
        // ViewModel под проверкой.
        val viewModel = collect()
        assertEquals(UiText.Res(R.string.call_ended_noAnswer), viewModel.uiState.value.endReason)

        // Когда: ссылка не открыта вовремя.
        calls.mutableState.value = CallState(
            phase = CallPhase.Ended(CallEndReason.WAIT_TIMEOUT),
            role = CallRole.CALLER,
            serial = 2,
            request = CallRequest(CallTarget.Link(), "id"),
            linkCode = "7K2M9QXA",
        )
        runCurrent()
        // Тогда: «Они ещё не открыли ссылку» и «Перезвонить по той же ссылке».
        assertEquals(UiText.Res(R.string.call_ended_waitTimeout), viewModel.uiState.value.endReason)
        assertEquals(UiText.Res(R.string.call_ended_recallLink), viewModel.uiState.value.recallTitle)
    }

    /** Отказы: у каждого свой текст; микрофон — кнопка настроек и нет «Перезвонить»; баланс — «Позвонить без перевода».
     * */
    @Test
    fun failuresHaveOwnTextsAndButtons() = runTest {
        // Дано: микрофон запрещён у звонящего.
        calls.mutableState.value = outgoing(CallPhase.Ended(CallEndReason.ERROR)) {
            it.copy(failure = CallFailure.MicrophoneDenied)
        }
        // ViewModel под проверкой.
        val viewModel = collect()
        // Тогда: текст про микрофон, кнопка настроек, перезвонить нельзя.
        assertEquals(UiText.Res(R.string.call_mic_denied), viewModel.uiState.value.endReason)
        assertTrue(viewModel.uiState.value.needsMicrophoneSettings)
        assertNull(viewModel.uiState.value.recallTitle)

        // Когда: микрофон запрещён у отвечающего.
        calls.mutableState.value = CallState(
            phase = CallPhase.Ended(CallEndReason.ERROR),
            role = CallRole.CALLEE,
            serial = 2,
            failure = CallFailure.MicrophoneDenied,
        )
        runCurrent()
        // Тогда: «чтобы отвечать на звонки».
        assertEquals(UiText.Res(R.string.call_mic_deniedAnswer), viewModel.uiState.value.endReason)

        // Когда: не хватило денег.
        calls.mutableState.value = outgoing(CallPhase.Ended(CallEndReason.ERROR)) {
            it.copy(failure = CallFailure.BalanceLow)
        }
        runCurrent()
        // Тогда: причина в конце звонка.
        assertEquals(UiText.Res(R.string.call_ended_balanceEmpty), viewModel.uiState.value.endReason)

        // Дано: остальные отказы — каждый своим текстом.
        val texts = listOf(
            CallFailure.Unreachable to R.string.call_ended_unreachable,
            CallFailure.Busy to R.string.call_ended_busy,
            CallFailure.CallerBusy to R.string.call_failure_callerBusy,
            CallFailure.CallsOff to R.string.call_failure_callsOff,
            CallFailure.GroupFull to R.string.call_failure_groupFullAndroid,
            CallFailure.TooManyCalls(45) to R.string.call_failure_tooManyCalls,
            CallFailure.NotificationsOff to R.string.communication_testRing_unreachable,
            CallFailure.Network to R.string.call_failure_network,
            CallFailure.LinkExpired to R.string.call_failure_linkExpired,
        )
        for ((failure, text) in texts) {
            calls.mutableState.value = outgoing(CallPhase.Ended(CallEndReason.ERROR)) { it.copy(failure = failure) }
            runCurrent()
            // Тогда: текст отказа.
            assertEquals(UiText.Res(text), viewModel.uiState.value.endReason)
        }
    }

    /** Блок гостя доступен после разговора по ссылке и пропадает, когда гость заблокирован. */
    @Test
    fun blockGuestAppearsAfterConversationAndDisappearsOnceBlocked() = runTest {
        // Дано: звонок по ссылке закончен после разговора.
        calls.mutableState.value = CallState(
            phase = CallPhase.Ended(CallEndReason.HANGUP_CALLEE),
            role = CallRole.CALLER,
            serial = 5,
            request = CallRequest(CallTarget.Link(), "id"),
            answeredAtMillis = 0L,
            endedAtMillis = 10_000L,
        )
        // ViewModel под проверкой.
        val viewModel = collect()
        assertTrue(viewModel.uiState.value.canBlockGuest)

        // Когда: блок прошёл.
        viewModel.onBlockGuest()
        runCurrent()

        // Тогда: кнопки больше нет.
        assertFalse(viewModel.uiState.value.canBlockGuest)
    }

    /** Намерения идут движку: ответить, положить, микрофон, звук, продолжить, перезвонить, закрыть. */
    @Test
    fun intentsGoToEngine() = runTest {
        // Дано: идёт разговор.
        calls.mutableState.value = outgoing(CallPhase.Active) { it.copy(answeredAtMillis = 0L) }
        // ViewModel под проверкой.
        val viewModel = collect()

        // Когда: нажаты кнопки.
        viewModel.onAnswer()
        viewModel.onHangUp()
        viewModel.onToggleMute()
        viewModel.onSelectRoute(CallRoute.SPEAKER)
        viewModel.onResumeFromHold()
        viewModel.onRecall()
        viewModel.onClose()
        runCurrent()

        // Тогда: движок получил каждое.
        assertEquals(1, calls.answers)
        assertEquals(1, calls.hangUps)
        assertEquals(
            listOf(CallControl.Mute(true), CallControl.SelectRoute(CallRoute.SPEAKER), CallControl.ResumeFromHold),
            calls.controls,
        )
        assertEquals(1, calls.recalls.size)
        assertEquals(1, calls.dismissals)
    }

    /** Меню «Звук»: «Гарнитура» только когда она подключена. */
    @Test
    fun routeMenuHasHeadsetOnlyWhenConnected() = runTest {
        // Дано: гарнитуры нет.
        calls.mutableState.value = outgoing(CallPhase.Active) { it.copy(answeredAtMillis = 0L) }
        // ViewModel под проверкой.
        val viewModel = collect()
        assertEquals(listOf(CallRoute.EARPIECE, CallRoute.SPEAKER), viewModel.uiState.value.routes)

        // Когда: гарнитуру подключили.
        calls.mutableState.value = calls.mutableState.value.copy(hasHeadset = true)
        runCurrent()

        // Тогда: три пункта.
        assertEquals(listOf(CallRoute.EARPIECE, CallRoute.SPEAKER, CallRoute.HEADSET), viewModel.uiState.value.routes)
    }

    /** ViewModel, который собирает состояние в фоне теста. */
    private fun TestScope.collect(): CallViewModel {
        // ViewModel под проверкой.
        val viewModel = CallViewModel(calls, communication, preferences, avatars, clock)
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        runCurrent()
        return viewModel
    }

    /** Значения тестов. */
    private companion object {
        /** Шаг таймера экрана, мс. */
        const val TICK = 1_001L
    }
}
