/*
 * IncomingLinkViewModelTest.kt
 * Inly Android · Тесты · Общение
 *
 * Что делает: проверяет экран ссылки приглашения: открытое приглашение предлагает «Добавить в контакты» с именем
 * пригласившего, добавление гасит код и спрашивает «Как записать?», просроченное и погашенное — текст отказа, звонок
 * по ссылке — «Ответить» (звонок идёт на своём экране) и «Отклонить»; закончившийся звонок — текст отказа; нет сети —
 * текст сети.
 * Зачем: ссылка из браузера или мессенджера добавляет контакт одним касанием; ошибка здесь — контакт без имени или
 * бесконечная загрузка.
 * Связи: IncomingLinkViewModel; фейки — FakeCommunicationService, FakeCommunicationPreferences, FakePushService.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.link.IncomingLinkStage
import chat.inly.messenger.features.communication.link.IncomingLinkViewModel
import chat.inly.messenger.models.communication.LinkInfo
import chat.inly.messenger.models.communication.LinkKind
import chat.inly.messenger.services.communication.CommunicationFailure
import chat.inly.messenger.services.testing.FakeCallLauncher
import chat.inly.messenger.services.testing.FakeCallService
import chat.inly.messenger.services.testing.FakeCommunicationPreferences
import chat.inly.messenger.services.testing.FakeCommunicationService
import chat.inly.messenger.services.testing.FakePushService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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

/** Тесты ViewModel экрана ссылки. */
@OptIn(ExperimentalCoroutinesApi::class)
class IncomingLinkViewModelTest {
    /** Контакты и приглашения. */
    private val communication = FakeCommunicationService()

    /** Данные «Общения» на телефоне. */
    private val preferences = FakeCommunicationPreferences()

    /** Пуши. */
    private val push = FakePushService()

    /** Звонки. */
    private val calls = FakeCallService()

    /** Начало звонков. */
    private val callLauncher = FakeCallLauncher()

    /** ViewModel под проверкой: код образца контракта. */
    private val viewModel = IncomingLinkViewModel("7K2M9QXA", communication, preferences, push, calls, callLauncher)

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

    /** Приглашение с именем: заголовок «Анна приглашает вас…», добавление — вопрос «Как записать?» с её именем. */
    @Test
    fun contactLinkOffersAddAndAsksName() = runTest {
        // Дано: открытое приглашение от Анны.
        communication.linkInfo = { code -> LinkInfo(code, LinkKind.CONTACT, state = "open", fromLabel = "Анна") }

        // Когда: экран открыт.
        viewModel.onAppear()
        runCurrent()

        // Тогда: предложение с именем.
        assertEquals(IncomingLinkStage.CONTACT, viewModel.uiState.value.stage)
        assertEquals(UiText.Res(R.string.incoming_contact_title, "Анна"), viewModel.uiState.value.title)

        // Когда: нажато «Добавить в контакты».
        viewModel.onAdd()
        runCurrent()

        // Тогда: код погашен, спрашиваем имя, профиль пушей ушёл на сервер (ERR-0204).
        assertTrue("redeem 7K2M9QXA" in communication.calls)
        assertEquals("Anna", viewModel.uiState.value.namePrompt?.suggestion)
        assertTrue("refresh" in push.calls)

        // Когда: имя сохранено.
        viewModel.onNameSaved("Аня")
        runCurrent()

        // Тогда: метка на телефоне, экран закрывается.
        assertEquals("Аня", preferences.prefs.value.label("new-contact"))
        assertTrue(viewModel.uiState.value.isFinished)
    }

    /** Приглашение без имени: нейтральный заголовок. */
    @Test
    fun contactLinkWithoutNameHasNeutralTitle() = runTest {
        // Когда: экран открыт для приглашения без имени.
        viewModel.onAppear()
        runCurrent()

        // Тогда: «Добавить в контакты Inly?».
        assertEquals(UiText.Res(R.string.incoming_contact_titleNoName), viewModel.uiState.value.title)
    }

    /** Погашенное приглашение и отказы сервера — своим текстом. */
    @Test
    fun redeemedAndFailedLinksShowReason() = runTest {
        // Дано: приглашение уже погашено.
        communication.linkInfo = { code -> LinkInfo(code, LinkKind.CONTACT, state = "redeemed") }

        // Когда: экран открыт.
        viewModel.onAppear()
        runCurrent()

        // Тогда: «Приглашение больше не действует».
        assertEquals(IncomingLinkStage.FAILED, viewModel.uiState.value.stage)
        assertEquals(UiText.Res(R.string.invite_error_expired), viewModel.uiState.value.failure)
    }

    /** Просроченное приглашение: отказ «приглашение больше не действует», код не гасится — контакт не появляется. */
    @Test
    fun `С5 просроченное приглашение — отказ без создания чата`() = runTest {
        // Дано: сервер говорит, что срок ссылки истёк.
        communication.failure = CommunicationFailure.EXPIRED

        // Когда: экран открыт.
        viewModel.onAppear()
        runCurrent()

        // Тогда: отказ своим текстом; код не гасился, собеседника в контактах нет — чат не создан.
        assertEquals(IncomingLinkStage.FAILED, viewModel.uiState.value.stage)
        assertEquals(UiText.Res(R.string.invite_error_expired), viewModel.uiState.value.failure)
        assertTrue(communication.calls.none { it.startsWith("redeem") })
        assertTrue(communication.state.value.contacts.isEmpty())
    }

    /** Нет сети — текст сети. */
    @Test
    fun networkFailureShowsNetworkText() = runTest {
        // Дано: сети нет.
        communication.failure = CommunicationFailure.NETWORK

        // Когда: экран открыт.
        viewModel.onAppear()
        runCurrent()

        // Тогда: «Нет интернета».
        assertEquals(UiText.Res(R.string.common_error_noInternet), viewModel.uiState.value.failure)
    }

    /** Ссылка-звонок: «Ответить» с именем звонящего; «Добавить» ничего не гасит. */
    @Test
    fun callLinkOffersAnswerWithCallerName() = runTest {
        // Дано: ссылка-звонок от Ани.
        communication.linkInfo = { code ->
            LinkInfo(code, LinkKind.CALL, state = "ringing", callId = "call-1", fromLabel = "Аня")
        }

        // Когда: экран открыт и нажато «Добавить» (кнопки нет, но намерение не должно ничего погасить).
        viewModel.onAppear()
        runCurrent()
        viewModel.onAdd()
        runCurrent()

        // Тогда: «Аня звонит вам через Сову», код не гасился.
        assertEquals(IncomingLinkStage.CALL, viewModel.uiState.value.stage)
        assertEquals(UiText.Res(R.string.incoming_call_title, "Аня"), viewModel.uiState.value.title)
        assertTrue(communication.calls.none { it.startsWith("redeem") })
    }

    /** «Ответить» отдаёт звонок движку с именем из ссылки и закрывает экран ссылки. */
    @Test
    fun answerHandsCallToEngineAndFinishes() = runTest {
        // Дано: ссылка-звонок от Ани.
        communication.linkInfo = { code ->
            LinkInfo(code, LinkKind.CALL, state = "ringing", callId = "call-1", fromLabel = "Аня")
        }
        viewModel.onAppear()
        runCurrent()

        // Когда: нажато «Ответить».
        viewModel.onAnswer()
        runCurrent()

        // Тогда: движок получил звонок и имя, экран закрыт, звонок не отклонялся.
        assertEquals(listOf("call-1" to "Аня"), calls.linkAnswers)
        assertTrue(viewModel.uiState.value.isFinished)
        assertTrue(callLauncher.declined.isEmpty())
    }

    /** «Отклонить» ссылку-звонок идёт на сервер; без звонка (приглашение) — ничего не отклоняется. */
    @Test
    fun declineTellsServerOnlyForCallLinks() = runTest {
        // Дано: ссылка-звонок без имени.
        communication.linkInfo = { code -> LinkInfo(code, LinkKind.CALL, state = "ringing", callId = "call-2") }
        viewModel.onAppear()
        runCurrent()
        assertEquals(UiText.Res(R.string.incoming_call_titleNoName), viewModel.uiState.value.title)

        // Когда: нажато «Отклонить».
        viewModel.onDecline()
        runCurrent()

        // Тогда: сервер получил отказ, экран закрыт, на звонок не отвечали.
        assertEquals(listOf("call-2"), callLauncher.declined)
        assertTrue(viewModel.uiState.value.isFinished)
        assertTrue(calls.linkAnswers.isEmpty())
    }

    /** Звонок по ссылке уже закончился — текст отказа, отвечать нечем. */
    @Test
    fun endedCallLinkShowsFailure() = runTest {
        // Дано: ссылка-звонок, который закончился.
        communication.linkInfo = { code -> LinkInfo(code, LinkKind.CALL, state = "ended", callId = "call-1") }

        // Когда: экран открыт и нажато «Ответить».
        viewModel.onAppear()
        runCurrent()
        viewModel.onAnswer()
        runCurrent()

        // Тогда: «Ссылка больше не действует», звонок не принимался.
        assertEquals(UiText.Res(R.string.call_failure_linkExpired), viewModel.uiState.value.failure)
        assertTrue(calls.linkAnswers.isEmpty())
    }

    /** «Не сейчас» закрывает экран, не трогая сервер; повторное открытие не повторяет запрос. */
    @Test
    fun dismissFinishesWithoutRedeem() = runTest {
        // Когда: экран открыт дважды (поворот), затем закрыт.
        viewModel.onAppear()
        viewModel.onAppear()
        runCurrent()
        viewModel.onDismiss()

        // Тогда: один запрос ссылки, код не гасился, экран закрывается.
        assertEquals(1, communication.calls.count { it.startsWith("link") })
        assertTrue(communication.calls.none { it.startsWith("redeem") })
        assertTrue(viewModel.uiState.value.isFinished)
        assertNull(viewModel.uiState.value.namePrompt)
        assertFalse(viewModel.uiState.value.isBusy)
    }
}
