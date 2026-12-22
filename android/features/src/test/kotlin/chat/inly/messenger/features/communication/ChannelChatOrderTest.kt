/*
 * ChannelChatOrderTest.kt
 * Inly Android · Тесты · Общение
 *
 * Что делает: проверяет место канала на вкладке «Чаты».
 * Зачем: новый пост приходит отдельно от сообщений группы и должен менять порядок списка (ERR-0139).
 * Связи: ChatsViewModel, FakeChatGroups.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.features.communication.chat.FakeChatGroups
import chat.inly.messenger.features.communication.chats.ChatsViewModel
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.communication.CommunicationState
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Порядок личных чатов и каналов (C-0076). */
@OptIn(ExperimentalCoroutinesApi::class)
class ChannelChatOrderTest {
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

    /** Новый пост поднимает канал прямо на открытой вкладке, ниже закрепов (ERR-0139). */
    @Test
    fun channelMovesOnPostWithoutChangingPinnedChats() = runTest {
        // Два контакта, один будет закреплён.
        val communication = FakeCommunicationService()
        communication.mutableState.value = CommunicationState(
            contacts = listOf(Contact(id = "pinned", createdAt = 1L), Contact(id = "recent", createdAt = 2L)),
            isLoaded = true,
        )
        // Канал старше недавнего чата.
        val groups = FakeChatGroups()
        groups.entry = channel()
        // Источник времени поста меняется независимо от каталога и истории сообщений.
        val times = MutableStateFlow<Map<String, Long>>(emptyMap())
        val viewModel = ChatsViewModel(
            callLauncher = FakeCallLauncher(),
            personalCall = FakeCallService().state,
            communication = communication,
            preferences = FakeCommunicationPreferences(),
            avatars = FakeAvatarService(),
            chat = ChatServices(
                FakeMessagesService(),
                FakeChatPreferences(),
                FakeAttachmentPreparer(),
                FakeVoiceRecorder(),
                FakeVoicePlayer(),
            ),
            groups = groups,
            channelPostTimes = times,
        )
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        viewModel.onTogglePin("pinned")
        advanceUntilIdle()
        assertEquals(listOf("pinned", "recent", "g:g1"), viewModel.uiState.value.rows.map { it.id })

        times.value = mapOf("g1" to 3L)
        advanceUntilIdle()
        assertEquals(listOf("pinned", "g:g1", "recent"), viewModel.uiState.value.rows.map { it.id })
        viewModel.onTogglePin("pinned")
        advanceUntilIdle()
        assertEquals("g:g1", viewModel.uiState.value.rows.first().id)
    }

    /** Канал с подпиской. */
    private fun channel() = GroupEntry(
        group = Group(
            id = "g1",
            kind = GroupKind.CHANNEL,
            title = "Семья",
            photoVersion = null,
            myRole = GroupRole.SUBSCRIBER,
            myMemberId = "m1",
            joinApproval = false,
            muted = false,
            memberCount = 2,
            createdAt = 1L,
        ),
        members = emptyList(),
    )
}
