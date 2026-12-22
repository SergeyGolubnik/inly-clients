/*
 * ChatsGroupCallTest.kt
 * Inly Android · Тесты · Общение
 *
 * Что делает: проверяет подпись звонка в списке чатов и сверку при возврате на вкладку.
 * Зачем: статус комнаты не должен менять сортировку, сохраняться после исключения или попадать в канал.
 * Связи: ChatsViewModel, ChatRig, FakeChatGroups и FakeGroupCalls.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.ChatRig
import chat.inly.messenger.features.communication.chat.FakeChatGroups
import chat.inly.messenger.features.communication.chats.ChatsViewModel
import chat.inly.messenger.features.communication.groupcall.FakeGroupCalls
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.groupcall.GroupCallInfo
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.testing.FakeAvatarService
import chat.inly.messenger.services.testing.FakeCallLauncher
import chat.inly.messenger.services.testing.FakeCallService
import chat.inly.messenger.services.testing.FakeCommunicationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** Подпись активной комнаты на вкладке чатов. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatsGroupCallTest {
    /** Фейки сообщений, настроек и вложений. */
    private val rig = ChatRig()

    /** В начале теста личных чатов нет. */
    private val communication = FakeCommunicationService()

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

    /** Звонок заменяет черновик до завершения и не двигает группу выше нового личного чата. */
    @Test
    fun groupCallUpdatesSubtitleWithoutMovingRow() = runTest {
        // Личный чат новее группы и старше начала звонка.
        communication.mutableState.value = CommunicationState(contacts = listOf(Contact(id = "c1", createdAt = 2L)))
        rig.chatPrefs.setDraft(GROUP_CHAT, "Позже")
        // Список подписан на изменения группы и её звонка.
        val groups = FakeChatGroups().apply { entry = groupEntry() }
        val calls = FakeGroupCalls()
        val model = groupModel(groups, calls)
        // Два участника, затем один.
        val call = activeCall()
        calls.mutableActive.value = mapOf(GROUP to call)
        advanceUntilIdle()
        assertEquals(listOf("c1", GROUP_CHAT), model.uiState.value.rows.map { it.id })
        assertEquals(UiText.Res(R.string.groupCall_bannerAndroid, 2), model.uiState.value.rows.last().subtitle)
        calls.mutableActive.value = mapOf(GROUP to call.copy(participants = listOf(ME)))
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.groupCall_bannerAndroid, 1), model.uiState.value.rows.last().subtitle)

        calls.mutableActive.value = emptyMap()
        advanceUntilIdle()
        assertEquals(
            UiText.Res(R.string.chat_preview_draft, UiText.Raw("Позже")),
            model.uiState.value.rows.last().subtitle,
        )
    }

    /** Возврат на вкладку сверяет только доступную группу с уже известным звонком. */
    @Test
    fun refreshesOnlyKnownCallsInAccessibleGroups() = runTest {
        // В кэше осталась недоступная группа, у доступной пока нет звонка.
        val groups = FakeChatGroups().apply { entry = groupEntry() }
        val calls = FakeGroupCalls()
        val model = groupModel(groups, calls)
        calls.mutableActive.value = mapOf("gone" to activeCall().copy(groupId = "gone"))
        model.onAppear()
        advanceUntilIdle()
        assertTrue(calls.calls.isEmpty())

        calls.mutableActive.value += GROUP to activeCall()
        model.onAppear()
        model.onDisappear()
        advanceUntilIdle()
        assertTrue(calls.calls.isEmpty())
        model.onAppear()
        model.onAppear()
        advanceUntilIdle()
        assertEquals(listOf("refreshActive $GROUP"), calls.calls)

        groups.entry = null
        model.onAppear()
        advanceUntilIdle()
        assertTrue(model.uiState.value.rows.isEmpty())

        // Даже при совпадении id канал не получает подпись или запрос звонка.
        val entry = groupEntry()
        groups.entry = entry.copy(group = entry.group.copy(kind = GroupKind.CHANNEL))
        model.onAppear()
        advanceUntilIdle()
        assertEquals(listOf("refreshActive $GROUP"), calls.calls)
        assertEquals(UiText.Plural(R.plurals.channels_chatSubtitle, 0), model.uiState.value.rows.single().subtitle)
    }

    /** Идущий звонок двух участников. */
    private fun activeCall() = GroupCallInfo(
        id = "call",
        groupId = GROUP,
        video = false,
        startedBy = ME,
        startedAt = NOW,
        ended = false,
        participants = listOf(ME, "m2"),
    )

    /** Группа «Семья»: я m1, m2 — второй участник. */
    private fun groupEntry() = GroupEntry(
        group = Group(
            id = GROUP,
            title = "Семья",
            photoVersion = null,
            myRole = GroupRole.MEMBER,
            myMemberId = ME,
            joinApproval = false,
            muted = false,
            memberCount = 2,
            createdAt = 1L,
        ),
        members = emptyList(),
    )

    /** ViewModel вкладки с группами: подписка на состояние до конца теста. */
    private fun TestScope.groupModel(groups: FakeChatGroups, calls: FakeGroupCalls): ChatsViewModel {
        // ViewModel под проверкой; часы и язык заданы тестом.
        val viewModel = ChatsViewModel(
            callLauncher = FakeCallLauncher(),
            personalCall = FakeCallService().state,
            communication = communication,
            preferences = rig.preferences,
            avatars = FakeAvatarService(),
            chat = ChatServices(rig.messages, rig.chatPrefs, rig.preparer, rig.recorder, rig.player),
            groups = groups,
            groupCalls = calls,
            wallClock = { NOW },
            locale = { Locale.ENGLISH },
        )
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        return viewModel
    }

    /** Значения тестов. */
    private companion object {
        /** «Сейчас» теста, секунды Unix. */
        const val NOW = 1_790_000_000L

        /** id группы в протоколе. */
        const val GROUP = "g1"

        /** Ключ чата группы в истории. */
        const val GROUP_CHAT = "g:g1"

        /** Мой `member_id` в группе. */
        const val ME = "m1"
    }
}
