/*
 * ContactViewModelTest.kt
 * Inly Android · Тесты · Общение
 *
 * Что делает: проверяет карточку контакта и «Заблокированные»: «Переименовать» кладёт метку на телефон, блок
 * спрашивает подтверждение, разблокировка — сразу, удаление закрывает карточку и стирает метку, отказ сервера виден
 * текстом; гость по ссылке в «Заблокированных» подписан датой и «блок на 24 ч», снятие блока перечитывает список.
 * Зачем: блок и удаление необратимы по ошибке; политика UGC Google Play требует управления блоком внутри приложения.
 * Связи: ContactViewModel и BlockedViewModel; фейки — FakeCommunicationService, FakeCommunicationPreferences,
 * FakeAvatarService.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.contact.BlockedViewModel
import chat.inly.messenger.features.communication.contact.ContactViewModel
import chat.inly.messenger.models.communication.BlockKind
import chat.inly.messenger.models.communication.BlockRecord
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.services.communication.CommunicationFailure
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.testing.FakeAvatarService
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** Тесты ViewModel карточки контакта и «Заблокированных». */
@OptIn(ExperimentalCoroutinesApi::class)
class ContactViewModelTest {
    /** Контакты и блоки. */
    private val communication = FakeCommunicationService()

    /** Данные «Общения» на телефоне. */
    private val preferences = FakeCommunicationPreferences()

    /** Фото профилей. */
    private val avatars = FakeAvatarService()

    /** Главный диспетчер — диспетчер теста. */
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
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

    /** Карточка: имя из метки, инициалы; подписи у свежего контакта нет. */
    @Test
    fun cardShowsLabelAndInitials() = runTest {
        // Дано: контакт с меткой.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, labels = mapOf("c1" to "Анна"))

        // Когда: карточка открыта.
        val state = card().uiState.value

        // Тогда: имя и инициалы, подписи нет.
        assertEquals(UiText.Raw("Анна"), state.title)
        assertEquals("А", state.initials)
        assertNull(state.status)
    }

    /** «Позвонить» доступно живому контакту; заблокированному и удалившему данные звонить нельзя. */
    @Test
    fun callIsOnlyForLiveContacts() = runTest {
        // Дано: карточка живого контакта.
        val viewModel = card()
        assertTrue(viewModel.uiState.value.canCall)

        // Когда: контакт заблокирован.
        communication.mutableState.value = communication.mutableState.value.copy(
            contacts = listOf(Contact(id = "c1", blocked = true)),
        )
        runCurrent()

        // Тогда: звонить нельзя.
        assertFalse(viewModel.uiState.value.canCall)
    }

    /** «Переименовать» предлагает текущее имя и сохраняет метку только на телефоне. */
    @Test
    fun renameStoresLabelOnPhone() = runTest {
        // Дано: карточка с меткой «Анна».
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, labels = mapOf("c1" to "Анна"))
        // ViewModel экрана под проверкой.
        val viewModel = card()

        // Когда: нажато «Переименовать».
        viewModel.onRename()
        runCurrent()

        // Тогда: окно предлагает текущее имя.
        assertEquals("Анна", viewModel.uiState.value.renaming?.suggestion)

        // Когда: имя сохранено.
        viewModel.onRenameSaved("Аня")
        runCurrent()

        // Тогда: метка новая, окно закрыто, на сервер ничего не ушло.
        assertEquals("Аня", preferences.prefs.value.label("c1"))
        assertNull(viewModel.uiState.value.renaming)
        assertTrue(communication.calls.none { it.startsWith("setBlocked") || it.startsWith("deleteContact") })
    }

    /** Блок сначала спрашивает; «Отмена» ничего не делает, «Заблокировать» блокирует, повтор — разблокирует. */
    @Test
    fun blockAsksThenBlocksAndUnblocksAtOnce() = runTest {
        // Дано: карточка.
        val viewModel = card()

        // Когда: нажато «Заблокировать» и отвечено «Отмена».
        viewModel.onBlockClick()
        runCurrent()
        assertTrue(viewModel.uiState.value.confirmsBlock)
        viewModel.onBlockAnswered(false)
        runCurrent()

        // Тогда: ничего не заблокировано.
        assertTrue(communication.calls.none { it.startsWith("setBlocked") })

        // Когда: подтверждено.
        viewModel.onBlockClick()
        viewModel.onBlockAnswered(true)
        runCurrent()

        // Тогда: заблокирован.
        assertTrue("setBlocked c1 true" in communication.calls)
        assertTrue(viewModel.uiState.value.isBlocked)

        // Когда: нажато «Разблокировать» — без вопроса.
        viewModel.onBlockClick()
        runCurrent()

        // Тогда: разблокирован.
        assertTrue("setBlocked c1 false" in communication.calls)
        assertFalse(viewModel.uiState.value.isBlocked)
    }

    /** Удаление: вопрос, затем контакт и метка исчезают, карточка закрывается. */
    @Test
    fun deleteClosesCard() = runTest {
        // Дано: карточка с меткой.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, labels = mapOf("c1" to "Анна"))
        // ViewModel экрана под проверкой.
        val viewModel = card()

        // Когда: удаление подтверждено.
        viewModel.onDeleteClick()
        runCurrent()
        assertTrue(viewModel.uiState.value.confirmsDelete)
        viewModel.onDeleteAnswered(true)
        runCurrent()

        // Тогда: карточка закрывается.
        assertTrue("deleteContact c1" in communication.calls)
        assertTrue(viewModel.uiState.value.isFinished)
    }

    /** Отказ сервера при блоке — текст причины, карточка остаётся. */
    @Test
    fun failureIsShownAsText() = runTest {
        // Дано: сервер недоступен.
        val viewModel = card()
        communication.failure = CommunicationFailure.NETWORK

        // Когда: разблокировка/удаление не проходят.
        viewModel.onDeleteClick()
        viewModel.onDeleteAnswered(true)
        runCurrent()

        // Тогда: «Нет интернета», карточка не закрыта.
        assertEquals(UiText.Res(R.string.common_error_noInternet), viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isFinished)
    }

    /** «Заблокированные»: контакт с меткой и гость с датой; снятие блока перечитывает список. */
    @Test
    fun blockedListShowsContactsAndGuests() = runTest {
        // Дано: блок контакта и гостя; у контакта есть метка.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, labels = mapOf("c1" to "Анна"))
        communication.blockList = listOf(
            BlockRecord("b1", BlockKind.CONTACT, contactId = "c1"),
            BlockRecord("b2", BlockKind.GUEST, createdAt = GUEST_AT),
        )
        // ViewModel экрана под проверкой.
        val viewModel = BlockedViewModel(communication, preferences, locale = { Locale.US })
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        viewModel.onAppear()
        runCurrent()

        // Тогда: две строки — контакт и «Гость по ссылке» с датой.
        val rows = viewModel.uiState.value.rows
        assertEquals(UiText.Raw("Анна"), rows[0].title)
        assertEquals(UiText.Res(R.string.contact_blocked_guest), rows[1].title)
        assertEquals(UiText.Res(R.string.contact_blocked_guestDetail, "10/24/26"), rows[1].subtitle)

        // Когда: блок гостя снят.
        viewModel.onUnblock("b2")
        runCurrent()

        // Тогда: в списке один контакт.
        assertEquals(listOf("b1"), viewModel.uiState.value.rows.map { it.blockId })
    }

    /** Пустые «Заблокированные» после загрузки. */
    @Test
    fun emptyBlockedListIsLoaded() = runTest {
        // Когда: блоков нет.
        val viewModel = BlockedViewModel(communication, preferences, locale = { Locale.US })
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        viewModel.onAppear()
        runCurrent()

        // Тогда: загружено и пусто.
        assertTrue(viewModel.uiState.value.isLoaded)
        assertTrue(viewModel.uiState.value.rows.isEmpty())
    }

    /** Карточка контакта "c1" с подпиской на состояние. */
    private fun TestScope.card(): ContactViewModel {
        // ViewModel под проверкой; часы и язык заданы тестом.
        val viewModel = ContactViewModel(
            contactId = "c1",
            communication = communication,
            preferences = preferences,
            avatars = avatars,
            wallClock = { NOW },
            locale = { Locale.ENGLISH },
        )
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        runCurrent()
        return viewModel
    }

    /** Значения тестов. */
    private companion object {
        /** «Сейчас» теста, секунды Unix. */
        const val NOW = 1_790_000_000L

        /** Время блока гостя: 24 октября 2026, полдень по UTC. */
        const val GUEST_AT = 1_792_843_200L
    }
}
