/*
 * CallSetupViewModelTest.kt
 * Inly Android · Тесты · Общение
 *
 * Что делает: проверяет экран набора: языки пары (мой язык интерфейса и язык контакта), главную кнопку и заявку на
 * звонок, вопрос имени для ссылки и кнопку «Видеозвонок».
 * Зачем: звонок с контактом бесплатен, а кнопка видео должна появляться только там, где телефон умеет видео.
 * Связи: CallSetupViewModel; фейки — FakeCommunicationService, FakeCommunicationPreferences, FakeCallLauncher.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.callsetup.CallSetupViewModel
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.services.call.CallPlacement
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.testing.FakeCallLauncher
import chat.inly.messenger.services.testing.FakeCommunicationPreferences
import chat.inly.messenger.services.testing.FakeCommunicationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** Тесты экрана набора. */
@OptIn(ExperimentalCoroutinesApi::class)
class CallSetupViewModelTest {
    /** Контакты. */
    private val communication = FakeCommunicationService()

    /** Данные «Общения» на телефоне. */
    private val preferences = FakeCommunicationPreferences()

    /** Начало звонков. */
    private val launcher = FakeCallLauncher()

    /** Главный диспетчер — диспетчер теста. */
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, displayName = "Аня")
        communication.mutableState.value = CommunicationState(
            contacts = listOf(Contact(id = "c1")),
            isLoaded = true,
        )
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Контакту: мой язык интерфейса, заголовок с именем, кнопка «Позвонить». */
    @Test
    fun contactTakesLanguageFromPhone() = runTest {
        // Когда: экран набора контакту c1 открыт.
        val state = setup("c1").uiState.value

        // Тогда: ru, кнопка «Позвонить».
        assertEquals("ru", state.myLanguage)
        assertEquals(UiText.Res(R.string.call_setup_call), state.primaryTitle)
        assertFalse(state.isLink)
    }

    /** «Позвонить»: заявка контакту; экран закрывается. */
    @Test
    fun startPlacesCall() = runTest {
        // Дано: экран набора контакту c1.
        val viewModel = setup("c1")

        // Когда: нажата главная кнопка.
        viewModel.onStart()
        runCurrent()

        // Тогда: звонок контакту; экран закрывается.
        assertEquals(listOf(CallPlacement(CallTarget.Contact("c1"))), launcher.placements)
        assertTrue(viewModel.uiState.value.isStarted)
    }

    /** Звонок по ссылке: спрашивает имя, если его нет; кнопка «Отправить ссылку»; цель — ссылка. */
    @Test
    fun linkCallAsksNameAndPlacesLinkTarget() = runTest {
        // Дано: имени нет.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true)

        // Когда: экран набора по ссылке открыт и введено имя.
        val viewModel = setup(null)
        val before = viewModel.uiState.value
        viewModel.onNameChange("Аня")
        runCurrent()

        // Тогда: вопрос остаётся, пока экран открыт; кнопка «Отправить ссылку»; звонок — по ссылке.
        assertTrue(before.asksName)
        assertTrue(viewModel.uiState.value.asksName)
        assertTrue(viewModel.uiState.value.isLink)
        assertEquals(UiText.Res(R.string.call_setup_sendLink), viewModel.uiState.value.primaryTitle)
        viewModel.onStart()
        runCurrent()
        assertEquals(CallTarget.Link(), launcher.placements.single().target)
    }

    /** Телефон умеет видео: контакту есть кнопка «Видеозвонок»; по ссылке её нет. */
    @Test
    fun videoButtonShownToContact() = runTest {
        assertTrue(setup("c1").uiState.value.showsVideoCall)
        assertFalse(setup("c1").uiState.value.videoUnavailable)
        // Звонок по ссылке видео из листа набора не начинает.
        assertFalse(setup(null).uiState.value.showsVideoCall)
    }

    /** Телефон не умеет видео: вместо кнопки — пояснение «видео недоступно». */
    @Test
    fun unsupportedPhoneExplainsInsteadOfButton() = runTest {
        launcher.videoSupported = false
        // ViewModel под проверкой.
        val viewModel = setup("c1")
        assertFalse(viewModel.uiState.value.showsVideoCall)
        assertTrue(viewModel.uiState.value.videoUnavailable)
    }

    /** «Видеозвонок» начинает тот же звонок с камерой. */
    @Test
    fun videoCallPlacesVideoRequest() = runTest {
        // ViewModel под проверкой.
        val viewModel = setup("c1")
        viewModel.onStartVideo()
        runCurrent()
        assertTrue(launcher.placements.single().video)
        assertTrue(viewModel.uiState.value.isStarted)
    }

    /** Обычный звонок видео не включает. */
    @Test
    fun plainCallHasNoVideo() = runTest {
        // ViewModel под проверкой.
        val viewModel = setup("c1")
        viewModel.onStart()
        runCurrent()
        assertFalse(launcher.placements.single().video)
    }

    /** Экран набора [contactId] (`null` — по ссылке) с подпиской на состояние. */
    private fun TestScope.setup(contactId: String?): CallSetupViewModel {
        // ViewModel под проверкой; язык интерфейса — русский.
        val viewModel = CallSetupViewModel(
            contactId = contactId,
            communication = communication,
            preferences = preferences,
            launcher = launcher,
            interfaceLanguage = { "ru" },
            locale = { Locale.ENGLISH },
        )
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        runCurrent()
        return viewModel
    }
}
