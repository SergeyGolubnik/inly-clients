/*
 * SimpleChatsTest.kt
 * Inly Android · Общение · Простой режим
 *
 * Что делает: проверяет выбор и порядок карточек, сохранность закрепов и адресата аудиозвонка.
 * Зачем: видимый список не должен зависеть от поиска, каналы и недоступные адресаты не подходят.
 * Связи: ChatsViewModel, SimpleChatActions, FakeCallLauncher.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.features.communication.chat.FakeChatGroups
import chat.inly.messenger.features.communication.chats.ChatsViewModel
import chat.inly.messenger.features.communication.groupcall.FakeGroupCalls
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.call.CallPlacement
import chat.inly.messenger.services.call.CallState
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.groupcall.GroupCallState
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.testing.FakeAttachmentPreparer
import chat.inly.messenger.services.testing.FakeAvatarService
import chat.inly.messenger.services.testing.FakeCallLauncher
import chat.inly.messenger.services.testing.FakeCallService
import chat.inly.messenger.services.testing.FakeChatPreferences
import chat.inly.messenger.services.testing.FakeCommunicationPreferences
import chat.inly.messenger.services.testing.FakeCommunicationService
import chat.inly.messenger.services.testing.FakeMessagesService
import chat.inly.messenger.services.testing.FakeVoicePlayer
import chat.inly.messenger.services.testing.FakeVoiceRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Простой режим, F34. */
@OptIn(ExperimentalCoroutinesApi::class)
class SimpleChatsTest {
    /** Контакты. */
    private val contacts = FakeCommunicationService()

    /** Выбор на этом телефоне. */
    private val preferences = FakeChatPreferences()

    /** Вызовы обычного запуска звонка без телефона. */
    private val calls = FakeCallLauncher()

    /** Личный звонок и своя комната, в которых может быть занят телефон. */
    private val personal = FakeCallService()

    /** Состояние участия, независимо от плашки группы. */
    private val conference = FakeGroupCalls()

    /** Одна группа с двумя участниками. */
    private val family = Group("family", "Family", null, GroupRole.MEMBER, "m1", false, false, 2, 1L)

    /** Каталог меняется независимо от запроса контактов. */
    private val groups = FakeChatGroups()

    /** Устанавливает тестовый диспетчер и текущие чаты. */
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        contacts.mutableState.value = CommunicationState(
            contacts = listOf(
                Contact(id = "a"),
                Contact(id = "b"),
                Contact(id = "blocked", blocked = true),
                Contact(id = "deleted", deleted = true),
                Contact(id = "archived"),
            ),
            isLoaded = true,
        )
        groups.entry = GroupEntry(family, emptyList())
        preferences.setPinnedChat("a", true)
        preferences.setArchivedChat("archived", true)
    }

    /** Возвращает диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Выбор не предзаполнен, не зависит от закрепов и переживает выключение. */
    @Test
    fun selectionSurvivesToggleAndSearch() = runTest {
        // Без включения режима исходный список остаётся обычным.
        val model = model()
        assertFalse(model.uiState.value.simpleMode)
        preferences.setSimpleMode(true)
        advanceUntilIdle()
        assertTrue(model.uiState.value.favorites.isEmpty())
        assertEquals(setOf("a", "b", family.chatKey), model.uiState.value.choices.map { it.id }.toSet())
        // Иной порядок, чем в списке с закрепом.
        val chosen = listOf("b", family.chatKey, "a")
        chosen.forEach { model.simple.select(it, true) }
        model.onSearchText("missing")
        advanceUntilIdle()
        assertTrue(model.uiState.value.rows.isEmpty())
        assertEquals(chosen, model.uiState.value.favorites.map { it.id })
        preferences.setSimpleMode(false)
        advanceUntilIdle()
        assertTrue(model.uiState.value.favorites.isEmpty())
        preferences.setSimpleMode(true)
        model.simple.select("b", false)
        advanceUntilIdle()
        assertEquals(listOf(family.chatKey, "a"), model.uiState.value.favorites.map { it.id })
        assertEquals(listOf("a"), preferences.prefs.value.pinnedChats)
        assertEquals(setOf("archived"), preferences.prefs.value.archivedChats)
        assertTrue(calls.placements.isEmpty())
    }

    /** Потеря членства и канал не должны показывать карточку, даже если локальный id сохранился. */
    @Test
    fun onlyCurrentOrdinaryGroups() = runTest {
        // Сохранённая группа существует в каталоге.
        val model = model()
        preferences.setSimpleMode(true)
        model.simple.select(family.chatKey, true)
        advanceUntilIdle()
        assertEquals(family.chatKey, model.uiState.value.favorites.single().id)
        // При обновлении контактов архив группы сохраняется.
        preferences.setArchivedChat(family.chatKey, true)
        contacts.mutableState.value = CommunicationState(isLoaded = true)
        advanceUntilIdle()
        assertTrue(model.uiState.value.favorites.isEmpty())
        assertTrue(model.uiState.value.archived.any { it.id == family.chatKey })
        preferences.setArchivedChat(family.chatKey, false)
        advanceUntilIdle()
        assertEquals(family.chatKey, model.uiState.value.favorites.single().id)
        groups.entry = null
        advanceUntilIdle()
        assertTrue(model.uiState.value.favorites.isEmpty())
        groups.entry = GroupEntry(family.copy(kind = GroupKind.CHANNEL), emptyList())
        advanceUntilIdle()
        assertTrue(model.uiState.value.choices.none { it.id == family.chatKey })
        assertTrue(model.uiState.value.favorites.isEmpty())
    }

    /** Повторная проверка после разрешения микрофона не даёт вызвать другой, бывший или заблокированный контакт. */
    @Test
    fun onlySelectedCurrentContactGetsOneVoiceCall() = runTest {
        // Локальные ключи могут остаться после потери доступа к чату.
        val model = model()
        groups.entry = null
        // Эти ключи больше не указывают на доступного адресата.
        val stale = listOf("blocked", "deleted", "archived", "missing", family.chatKey)
        (stale + "b").forEach { preferences.setFavorite(it, true) }
        model.simple.call("b")
        preferences.setSimpleMode(true)
        advanceUntilIdle()
        assertEquals("b", model.uiState.value.favorites.single().id)
        stale.forEach(model.simple::call)
        model.simple.call("a")
        model.simple.call("b")
        advanceUntilIdle()
        // Кнопка ещё была видна, пока ожидали ответа системы.
        contacts.mutableState.value = CommunicationState(contacts = listOf(Contact("b", blocked = true)))
        model.simple.call("b")
        advanceUntilIdle()
        assertTrue(model.uiState.value.favorites.isEmpty())
        assertEquals(listOf(CallPlacement(CallTarget.Contact("b"), video = false)), calls.placements)
    }

    /** Занятый телефон не вызывает второй разговор даже после задержанного ответа на запрос микрофона. */
    @Test
    fun busyPhoneDisablesCalls() = runTest {
        // Один активный контакт в избранном.
        val model = model()
        preferences.setSimpleMode(true)
        model.simple.select("a", true)
        personal.mutableState.value = CallState(phase = CallPhase.Incoming)
        assertFalse(model.simple.available.first())
        model.simple.call("a")
        personal.mutableState.value = CallState()
        conference.mutableState.value = GroupCallState(phase = GroupCallState.Phase.CONNECTING)
        assertFalse(model.simple.available.first())
        model.simple.call("a")
        conference.mutableState.value = GroupCallState(phase = GroupCallState.Phase.LIVE)
        model.simple.call("a")
        advanceUntilIdle()
        assertTrue(calls.placements.isEmpty())
        conference.mutableState.value = GroupCallState()
        assertTrue(model.simple.available.first())
    }

    /** Активная подписка вкладки. */
    private fun TestScope.model(): ChatsViewModel {
        // Собранная вкладка с тестовыми зависимостями.
        val model = ChatsViewModel(
            communication = contacts,
            preferences = FakeCommunicationPreferences(),
            avatars = FakeAvatarService(),
            chat = ChatServices(
                FakeMessagesService(),
                preferences,
                FakeAttachmentPreparer(),
                FakeVoiceRecorder(),
                FakeVoicePlayer(),
            ),
            groups = groups,
            callLauncher = calls,
            personalCall = personal.state,
            groupCalls = conference,
        )
        model.uiState.launchIn(backgroundScope)
        advanceUntilIdle()
        return model
    }
}
