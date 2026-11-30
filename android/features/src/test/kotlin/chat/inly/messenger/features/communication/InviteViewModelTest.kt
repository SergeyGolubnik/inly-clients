/*
 * InviteViewModelTest.kt
 * Inly Android · Тесты · Общение
 *
 * Что делает: проверяет экран «Добавить контакт»: вопрос об имени, код после «Продолжить», смена языка отзывает старый
 * код, ручной ввод (неверный код — подсказка; верный — погашение и «Как записать?»), QR через тот же разбор, опрос
 * «код погашен?» с новым кодом (ERR-0235 iOS), уведомления после добавления контакта (ERR-0204 iOS).
 * Зачем: приглашение — основной путь добавить человека; ошибка здесь — вечное «Создаём код…» или контакт без имени.
 * Связи: InviteViewModel; фейки — FakeCommunicationService, FakeCommunicationPreferences, FakeAvatarService,
 * FakePushService.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.invite.InviteField
import chat.inly.messenger.features.communication.invite.InviteViewModel
import chat.inly.messenger.features.communication.model.CameraAccess
import chat.inly.messenger.features.communication.model.InviteTab
import chat.inly.messenger.models.communication.LinkInfo
import chat.inly.messenger.models.communication.LinkKind
import chat.inly.messenger.services.communication.CommunicationFailure
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.push.PushPermission
import chat.inly.messenger.services.push.PushState
import chat.inly.messenger.services.testing.FakeAvatarService
import chat.inly.messenger.services.testing.FakeCommunicationPreferences
import chat.inly.messenger.services.testing.FakeCommunicationService
import chat.inly.messenger.services.testing.FakePushService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** Тесты ViewModel экрана «Добавить контакт». */
@OptIn(ExperimentalCoroutinesApi::class)
class InviteViewModelTest {
    /** Контакты и приглашения. */
    private val communication = FakeCommunicationService()

    /** Данные «Общения» на телефоне. */
    private val preferences = FakeCommunicationPreferences()

    /** Фото профилей. */
    private val avatars = FakeAvatarService()

    /** Пуши. */
    private val push = FakePushService()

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

    /** Имени нет: экран спрашивает его и не создаёт код; «Продолжить» создаёт. */
    @Test
    fun asksNameBeforeFirstCode() = runTest {
        // Дано: имя не задано.
        val viewModel = open()

        // Тогда: вопрос об имени, кода нет.
        assertTrue(viewModel.uiState.value.asksName)
        assertEquals(0, communication.inviteCount)

        // Когда: имя введено и подтверждено.
        viewModel.onTextChange(InviteField.NAME, "Анна")
        viewModel.onNameConfirm()
        runCurrent()

        // Тогда: код создан со ссылкой и кодом для глаз; вопроса больше нет.
        val state = viewModel.uiState.value
        assertFalse(state.asksName)
        assertEquals("https://inly.chat/c/CODE0001", state.inviteUrl)
        assertEquals("CODE-0001", state.displayCode)
        assertEquals("А", state.initials)
        assertNotNull(state.shareText)
    }

    /** Имя уже есть: код создаётся сразу, без вопроса. */
    @Test
    fun knownNameCreatesCodeAtOnce() = runTest {
        // Дано: имя сохранено раньше.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, displayName = "Анна")

        // Когда: экран открыт.
        val state = open().uiState.value

        // Тогда: вопроса нет, код есть.
        assertFalse(state.asksName)
        assertNotNull(state.inviteUrl)
    }

    /** Ручной ввод: не код — подсказка, верный код — погашение и вопрос «Как записать?» с именем пригласившего. */
    @Test
    fun manualCodeIsValidatedAndRedeemed() = runTest {
        // Дано: экран на вкладке «Сканировать».
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, displayName = "Анна")
        // ViewModel экрана под проверкой.
        val viewModel = open()
        viewModel.onTabSelect(InviteTab.SCAN)

        // Когда: введён неверный код.
        viewModel.onTextChange(InviteField.MANUAL_CODE, "12345")
        viewModel.onAddByCode()
        runCurrent()

        // Тогда: подсказка, сервер не трогали.
        assertEquals(UiText.Res(R.string.invite_scan_invalid), viewModel.uiState.value.error)
        assertTrue(communication.calls.none { it.startsWith("redeem") })

        // Когда: введён верный код (строчные, с дефисом).
        viewModel.onTextChange(InviteField.MANUAL_CODE, "7k2m-9qxa")
        runCurrent()
        assertTrue(viewModel.uiState.value.canAddByCode)
        viewModel.onAddByCode()
        runCurrent()

        // Тогда: погашен канонический код; спрашиваем имя, предложенное пригласившим; ввод очищен.
        assertTrue("redeem 7K2M9QXA" in communication.calls)
        assertEquals("new-contact", viewModel.uiState.value.namePrompt?.contactId)
        assertEquals("Anna", viewModel.uiState.value.namePrompt?.suggestion)
        assertEquals("", viewModel.uiState.value.manualCode)
        assertTrue("refresh" in push.calls)
    }

    /** Имя сохраняется как метка контакта на телефоне, пропуск оставляет контакт безымянным. */
    @Test
    fun nameAnswerStoresLabelOrSkips() = runTest {
        // Дано: контакт добавлен ссылкой QR.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, displayName = "Анна")
        // ViewModel экрана под проверкой.
        val viewModel = open()
        viewModel.onScanned("https://inly.chat/c/7K2M9QXA")
        runCurrent()

        // Когда: имя сохранено.
        viewModel.onNameAnswered("Мама")
        runCurrent()

        // Тогда: метка на телефоне, вопрос закрыт.
        assertEquals("Мама", preferences.prefs.value.label("new-contact"))
        assertNull(viewModel.uiState.value.namePrompt)

        // Когда: второй контакт — вопрос пропущен.
        communication.redeemedContact = communication.redeemedContact.copy(id = "second")
        viewModel.onScanned("inly://c/7K2M9QXA")
        runCurrent()
        viewModel.onNameAnswered(null)

        // Тогда: метки у второго нет.
        assertNull(preferences.prefs.value.label("second"))
    }

    /** Отказы погашения показываются своим текстом. */
    @Test
    fun redeemFailureShowsReason() = runTest {
        // Дано: собственный код.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, displayName = "Анна")
        // ViewModel экрана под проверкой.
        val viewModel = open()
        communication.failure = CommunicationFailure.OWN_INVITE

        // Когда: отсканирован свой QR.
        viewModel.onScanned("https://inly.chat/c/7K2M9QXA")
        runCurrent()

        // Тогда: «Это ваше приглашение», камера снова свободна.
        assertEquals(UiText.Res(R.string.invite_error_own), viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isRedeeming)
    }

    /** Чужой QR (не ссылка приглашения) — подсказка без обращения к серверу. */
    @Test
    fun foreignQrIsRejected() = runTest {
        // Дано: экран.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, displayName = "Анна")
        // ViewModel экрана под проверкой.
        val viewModel = open()

        // Когда: QR с чужой ссылкой.
        viewModel.onScanned("https://example.com/menu")
        runCurrent()

        // Тогда: подсказка.
        assertEquals(UiText.Res(R.string.invite_scan_invalid), viewModel.uiState.value.error)
        assertTrue(communication.calls.none { it.startsWith("redeem") })
    }

    /** Опрос: когда код погашен, спрашиваем имя, обновляем список и выдаём новый код (ERR-0235 iOS). */
    @Test
    fun redeemedCodeRefreshesAndIssuesNewOne() = runTest {
        // Дано: экран с кодом; на третьем опросе код «погашен» новым контактом.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, displayName = "Анна")
        var polls = 0 // сколько раз спросили состояние кода
        communication.linkInfo = { code ->
            polls += 1
            if (code != "CODE0001" || polls < 3) {
                LinkInfo(code, LinkKind.CONTACT, state = "open")
            } else {
                LinkInfo(code, LinkKind.CONTACT, state = "redeemed", contactId = "joined")
            }
        }
        // ViewModel экрана под проверкой.
        val viewModel = open(pollMillis = POLL)

        // Когда: проходит время трёх опросов.
        advanceTimeBy(POLL * 4)
        runCurrent()

        // Тогда: спрашиваем имя нового контакта, список обновлён, выдан второй код.
        assertEquals("joined", viewModel.uiState.value.namePrompt?.contactId)
        assertTrue("refresh" in communication.calls)
        assertEquals(2, communication.inviteCount)
        assertEquals("https://inly.chat/c/CODE0002", viewModel.uiState.value.inviteUrl)
    }

    /** Личная ссылка (C-0018): каждый новый добавившийся — «Как записать?», код тот же, прежний не спрашивается. */
    @Test
    fun personalLinkPromptsForEachNewContactAndKeepsCode() = runTest {
        // Дано: личная ссылка; до экрана по ней уже добавился «old», на четвёртом опросе — «fresh».
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, displayName = "Анна")
        communication.reusableInvites = true
        var polls = 0 // сколько раз спросили состояние кода
        communication.linkInfo = { code ->
            polls += 1
            val joined = if (polls < 4) "old" else "fresh" // последний добавившийся
            LinkInfo(code, LinkKind.CONTACT, state = "open", contactId = joined, reusable = true)
        }
        // ViewModel экрана под проверкой.
        val viewModel = open(pollMillis = POLL)

        // Когда: два опроса — только «old».
        advanceTimeBy(POLL * 2 + 1)
        runCurrent()
        assertNull(viewModel.uiState.value.namePrompt)

        // Когда: ещё опросы — появился «fresh».
        advanceTimeBy(POLL * 3)
        runCurrent()

        // Тогда: спрашиваем имя «fresh», код не сменился, второй не выдан.
        assertEquals("fresh", viewModel.uiState.value.namePrompt?.contactId)
        assertEquals(1, communication.inviteCount)
        assertEquals("https://inly.chat/c/CODE0001", viewModel.uiState.value.inviteUrl)
    }

    /** Камера: ответ системы меняет доступ; при выключенных уведомлениях под QR предупреждение. */
    @Test
    fun cameraAndNotificationsAreInState() = runTest {
        // Дано: экран.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, displayName = "Анна")
        // ViewModel экрана под проверкой.
        val viewModel = open()
        assertEquals(CameraAccess.UNKNOWN, viewModel.uiState.value.cameraAccess)

        // Когда: камера разрешена, уведомления запрещены.
        viewModel.onCameraPermission(true)
        push.mutableState.value = PushState(permission = PushPermission.DENIED)
        runCurrent()

        // Тогда: камера доступна; предупреждение есть; кнопка просит разрешение.
        assertEquals(CameraAccess.GRANTED, viewModel.uiState.value.cameraAccess)
        assertTrue(viewModel.uiState.value.notificationsOff)
        viewModel.onAllowNotifications()
        assertTrue("requestPermission" in push.calls)
    }

    /** Отзыв кода «Моего QR» из «Моих приглашений»: экран выдаёт новый код; отзыв чужого код экрана не трогает. */
    @Test
    fun revokedOwnCodeCreatesNewInvite() = runTest {
        // Дано: имя есть, код «Моего QR» создан.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, displayName = "Анна")
        // ViewModel экрана под проверкой.
        val viewModel = open()
        assertEquals(1, communication.inviteCount)

        // Когда: отозван другой код устройства.
        viewModel.onInviteRevoked("OTHER001")
        runCurrent()

        // Тогда: экран не менялся, новый код не создавался.
        assertEquals(1, communication.inviteCount)

        // Когда: отозван код «Моего QR».
        viewModel.onInviteRevoked("CODE0001")
        runCurrent()

        // Тогда: на экране новый код.
        assertEquals(2, communication.inviteCount)
        assertEquals("https://inly.chat/c/CODE0002", viewModel.uiState.value.inviteUrl)
    }

    /** ViewModel, открытый экраном и подписанный на состояние. */
    private fun TestScope.open(pollMillis: Long = InviteViewModel.REDEMPTION_POLL_MILLIS): InviteViewModel {
        // ViewModel под проверкой.
        val viewModel = InviteViewModel(
            communication = communication,
            preferences = preferences,
            avatars = avatars,
            push = push,
            locale = { Locale.ENGLISH },
            pollMillis = pollMillis,
        )
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        // Конец теста: опрос останавливается, иначе его пауза в виртуальном времени не кончится никогда.
        backgroundScope.launch {
            try {
                awaitCancellation()
            } finally {
                viewModel.onVisibilityChange(visible = false)
            }
        }
        viewModel.onVisibilityChange(visible = true)
        runCurrent()
        return viewModel
    }

    /** Значения тестов. */
    private companion object {
        /** Пауза опроса в тесте, мс. */
        const val POLL = 100L
    }
}
