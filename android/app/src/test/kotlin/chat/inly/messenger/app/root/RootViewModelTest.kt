/*
 * RootViewModelTest.kt
 * Inly Android · App · Тесты ViewModel корня
 *
 * Что делает: проверяет корень приложения: первый слой по состоянию онбординга, обновление пушей при появлении,
 * лист уведомлений после онбординга и в свой срок, системный запрос разрешения, переход по касанию пуша и ссылку
 * приглашения.
 * Зачем: корень решает, что человек видит первым; вкладки не должны мелькать перед онбордингом, а лист — появляться
 * поверх другого листа.
 * Связи: проверяет RootViewModel с FakeOnboardingService, FakePushService, FakePushTaps и FakeIncomingLinks
 * (testFixtures :services). Аналог на iOS — RootViewModelTests.swift.
 */

package chat.inly.messenger.app.root

import app.cash.turbine.test
import chat.inly.messenger.services.onboarding.OnboardingState
import chat.inly.messenger.services.push.PushLink
import chat.inly.messenger.services.testing.FakeIncomingLinks
import chat.inly.messenger.services.testing.FakeOnboardingService
import chat.inly.messenger.services.testing.FakePushService
import chat.inly.messenger.services.testing.FakePushTaps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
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

/** Тесты ViewModel корня приложения. */
@OptIn(ExperimentalCoroutinesApi::class)
class RootViewModelTest {
    /** Диспетчер теста: на нём работает viewModelScope. */
    private val dispatcher = StandardTestDispatcher()

    /** Онбординг: отметка ещё читается с диска. */
    private val onboarding = FakeOnboardingService(OnboardingState())

    /** Пуши: система ещё не спрашивала. */
    private val push = FakePushService()

    /** Касания пушей. */
    private val pushTaps = FakePushTaps()

    /** Ссылки приглашений. */
    private val incomingLinks = FakeIncomingLinks()

    /** Главный поток на время теста — диспетчер теста: на нём работает viewModelScope. */
    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    /** Возвращает главный поток. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Пока отметка читается — загрузка; первый запуск — онбординг; после него — вкладки. Вкладки не мелькают. */
    @Test
    fun gateFollowsOnboarding() = runTest(dispatcher) {
        viewModel().uiState.test {
            // Дано: отметка онбординга ещё читается.
            assertEquals(RootGate.LOADING, awaitItem().gate)

            // Когда: отметка прочитана — первый запуск.
            onboarding.mutableState.value = OnboardingState(isSeen = false, isPresented = true)
            assertEquals(RootGate.ONBOARDING, awaitItem().gate)

            // Когда: онбординг пройден.
            onboarding.finish()

            // Тогда: сразу вкладки, без промежуточных состояний.
            assertEquals(RootGate.MAIN, awaitItem().gate)
            expectNoEvents()
        }
    }

    /** Повторный запуск: онбординг показан раньше — сразу вкладки. */
    @Test
    fun seenOnboardingGoesStraightToTabs() = runTest(dispatcher) {
        // Дано: онбординг пройден в прошлом запуске.
        onboarding.mutableState.value = OnboardingState(isSeen = true, isPresented = false)

        viewModel().uiState.test {
            // Тогда: после начального значения — вкладки.
            assertEquals(RootGate.LOADING, awaitItem().gate)
            assertEquals(RootGate.MAIN, awaitItem().gate)
        }
    }

    /** Появление экрана перечитывает пуши и предлагает лист, если пришёл его срок. */
    @Test
    fun appearRefreshesPush() = runTest(dispatcher) {
        // Дано: вкладки открыты.
        onboarding.mutableState.value = OnboardingState(isSeen = true, isPresented = false)
        // ViewModel под проверкой.
        val viewModel = viewModel()

        // Когда: экран появился.
        viewModel.onAppear()

        // Тогда: пуши перечитаны, лист предложен свободному экрану.
        assertEquals(listOf("refresh", "offerIfDue(false, true)"), push.calls)
    }

    /** Открыт лист уведомлений: новый лист не предлагается — экран занят. */
    @Test
    fun appearWithOpenSheetOffersBlocked() = runTest(dispatcher) {
        // Дано: вкладки открыты и лист уведомлений уже открыт.
        onboarding.mutableState.value = OnboardingState(isSeen = true, isPresented = false)
        push.offerAfterOnboarding()

        // Когда: экран появился.
        viewModel().onAppear()

        // Тогда: предложение листа — с пометкой «занят».
        assertEquals("offerIfDue(true, true)", push.calls.last())
    }

    /** Онбординг закрыт: лист уведомлений — после паузы анимации, не раньше. */
    @Test
    fun onboardingClosedOffersSheetAfterDelay() = runTest(dispatcher) {
        // Дано: ViewModel корня.
        val viewModel = viewModel()

        // Когда: онбординг закрыт; время чуть меньше паузы, затем пауза прошла.
        viewModel.onOnboardingClosed()
        advanceTimeBy(RootViewModel.PUSH_PROMPT_DELAY_MILLIS - 1)
        runCurrent()
        val early = push.calls.toList() // вызовы до конца паузы
        advanceUntilIdle()

        // Тогда: лист предложен только после паузы.
        assertTrue(early.isEmpty())
        assertEquals(listOf("offerAfterOnboarding"), push.calls)
    }

    /** Лист уведомлений и системный запрос — в состоянии; ответ системы и погашенная просьба — в сервис. */
    @Test
    fun pushSheetAndPermissionRequest() = runTest(dispatcher) {
        // Дано: вкладки открыты.
        onboarding.mutableState.value = OnboardingState(isSeen = true, isPresented = false)
        // ViewModel под проверкой.
        val viewModel = viewModel()

        viewModel.uiState.test {
            skipItems(2)

            // Когда: лист открыт, «Разрешить» — просьба системного запроса.
            push.offerAfterOnboarding()
            val sheet = awaitItem() // состояние с листом
            push.accept()
            val request = awaitItem() // состояние с просьбой запроса
            viewModel.onNotificationRequestHandled()
            viewModel.onNotificationPermission(granted = true)

            // Тогда: лист был виден, затем просьба; ответ ушёл в сервис.
            assertTrue(sheet.isPushConsentPresented)
            assertTrue(request.requestsNotificationPermission)
            assertFalse(request.isPushConsentPresented)
            assertFalse(awaitItem().requestsNotificationPermission)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals("permissionAnswered(true)", push.calls.last())
    }

    /** Касание пуша: место — в состоянии, после перехода — погашено. */
    @Test
    fun pushLinkWaitsForRoot() = runTest(dispatcher) {
        // Дано: вкладки открыты.
        onboarding.mutableState.value = OnboardingState(isSeen = true, isPresented = false)
        // ViewModel под проверкой.
        val viewModel = viewModel()

        viewModel.uiState.test {
            skipItems(2)

            // Когда: касание пуша о новом сообщении, корень перешёл.
            pushTaps.mutableLink.value = PushLink.MESSAGES
            val link = awaitItem().pushLink // место в состоянии
            viewModel.onPushLinkHandled()

            // Тогда: место было, затем погасло.
            assertEquals(PushLink.MESSAGES, link)
            assertNull(awaitItem().pushLink)
        }
    }

    /** Ссылка приглашения из интента попадает в состояние корня и гасится после перехода. */
    @Test
    fun inviteCodeIsInStateUntilHandled() = runTest(dispatcher) {
        // Дано: вкладки открыты, ссылка пришла из интента.
        onboarding.mutableState.value = OnboardingState(isSeen = true, isPresented = false)
        incomingLinks.receive("7K2M9QXA")
        // ViewModel под проверкой, подписанная на состояние.
        val viewModel = viewModel()
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        advanceUntilIdle()

        // Тогда: код в состоянии.
        assertEquals("7K2M9QXA", viewModel.uiState.value.inviteCode)

        // Когда: корень показал экран ссылки.
        viewModel.onInviteCodeHandled()
        advanceUntilIdle()

        // Тогда: просьба погашена.
        assertNull(viewModel.uiState.value.inviteCode)
    }

    /** ViewModel корня над фейками теста. */
    private fun viewModel(): RootViewModel = RootViewModel(
        onboarding = onboarding,
        push = push,
        links = RootLinks(pushTaps, incomingLinks),
    )
}
