/*
 * ChatDisappearTimerTest.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: проверяет выбор таймера исчезающих сообщений (C-0068): личный чат шлёт сервисную строку `svc: "dt"`,
 * тот же срок ничего не шлёт, включённый таймер виден в состоянии и в шапке, в группе таймер меняют только владелец
 * и админ.
 * Зачем: ADR-075 — таймер стирает сообщения у всех, поэтому ошибка в правах или лишняя строка в ленте путают.
 * Связи: ChatViewModel, ChatStateBuilder; фейки — ChatRig (сообщения :services) и FakeChatGroups (свой файл).
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.features.communication.chat.presentation.DisappearLabels
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.testing.FakeAvatarService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты выбора таймера исчезающих сообщений. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatDisappearTimerTest {
    /** Чат под тестом: сообщения, контакты и метки из фейков. */
    private val rig = ChatRig()

    /** Группы: группа чата `g:<id>` под проверкой. */
    private val groups = FakeChatGroups()

    /** Главный диспетчер — немедленный диспетчер теста. */
    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Личный чат: выбранный срок уходит сервисной строкой, лист закрыт. */
    @Test
    fun personalPickSendsTimer() = runTest {
        // Дано: личный чат, таймер выключен, лист выбора открыт.
        val model = rig.model().also { collect(it) }
        assertTrue(model.uiState.value.canChangeTimer)
        assertEquals(0, model.uiState.value.disappearTimer)
        model.onDisappearOpen()
        assertTrue(model.uiState.value.disappearSheet)

        // Когда: выбран срок «7 дней».
        model.onDisappearPick(DisappearLabels.WEEK)

        // Тогда: таймер ушёл в сервис сообщений, лист закрыт.
        assertEquals(listOf("timer:${ChatRig.CHAT}:${DisappearLabels.WEEK}"), timerCalls())
        assertFalse(model.uiState.value.disappearSheet)
    }

    /** Тот же срок: ничего не отправляется и лента не растёт лишней строкой. */
    @Test
    fun sameTimerSendsNothing() = runTest {
        // Дано: в чате уже стоит срок «7 дней».
        rig.messages.timers[ChatRig.CHAT] = DisappearLabels.WEEK
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Когда: выбран тот же срок.
        model.onDisappearPick(DisappearLabels.WEEK)

        // Тогда: сервис не звали, лист закрыт.
        assertTrue(timerCalls().isEmpty())
        assertFalse(model.uiState.value.disappearSheet)
    }

    /** Включённый таймер виден в состоянии и в шапке — у имени значок. */
    @Test
    fun personalTimerShowsInHeader() = runTest {
        // Дано: таймер чата включён на 7 дней.
        rig.messages.timers[ChatRig.CHAT] = DisappearLabels.WEEK

        // Когда: состояние собрано.
        val state = rig.model().also { collect(it) }.uiState.value

        // Тогда: срок в состоянии, в шапке — значок таймера.
        assertEquals(DisappearLabels.WEEK, state.disappearTimer)
        assertTrue(state.header.disappearing)
    }

    /** Группа, участник без прав: таймер менять нельзя, лист не открывается, сервис не зовётся. */
    @Test
    fun groupMemberCannotChangeTimer() = runTest {
        // Дано: я участник группы с таймером «1 день».
        groups.entry = entry(GroupRole.MEMBER, DisappearLabels.DAY)

        // Когда: чат группы открыт.
        val model = groupModel().also { collect(it) }

        // Тогда: менять нельзя, срок группы виден, лист не открывается.
        assertFalse(model.uiState.value.canChangeTimer)
        assertEquals(DisappearLabels.DAY, model.uiState.value.disappearTimer)
        model.onDisappearOpen()
        assertFalse(model.uiState.value.disappearSheet)

        // Когда: срок всё же выбран напрямую.
        model.onDisappearPick(DisappearLabels.MONTH)

        // Тогда: группа не получала смену таймера.
        assertTrue(groups.calls.none { it.startsWith("setDisappear") })
    }

    /** Группа, админ: срок меняется через группу, лист закрыт. */
    @Test
    fun groupAdminPicksTimer() = runTest {
        // Дано: я админ группы, таймер выключен.
        groups.entry = entry(GroupRole.ADMIN, 0)
        // Модель чата группы под тестом.
        val model = groupModel().also { collect(it) }

        // Когда: открыт лист и выбран срок «1 день».
        assertTrue(model.uiState.value.canChangeTimer)
        model.onDisappearOpen()
        assertTrue(model.uiState.value.disappearSheet)
        model.onDisappearPick(DisappearLabels.DAY)

        // Тогда: таймер ушёл в группу, лист закрыт.
        assertEquals(listOf("setDisappear ${DisappearLabels.DAY}"), groups.calls)
        assertFalse(model.uiState.value.disappearSheet)
    }

    /** Чат группы над фейками. */
    private fun groupModel(): ChatViewModel = ChatViewModel(
        contactId = GROUP_CHAT,
        deps = ChatDependencies(
            communication = rig.communication,
            preferences = rig.preferences,
            avatars = FakeAvatarService(),
            chat = ChatServices(
                messages = rig.messages,
                preferences = rig.chatPrefs,
                preparer = rig.preparer,
                recorder = rig.recorder,
                player = rig.player,
                groups = groups,
            ),
        ),
        env = rig.environment(),
    )

    /** Подписка на состояние чата: без неё `stateIn` не собирает ленту. */
    private fun TestScope.collect(model: ChatViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
    }

    /** Вызовы смены таймера личного чата по порядку. */
    private fun timerCalls(): List<String> = rig.messages.calls.filter { it.startsWith("timer:") }

    /** Группа «Семья» из меня одного с ролью [role] и таймером [timer], секунды. */
    private fun entry(role: GroupRole, timer: Int): GroupEntry = GroupEntry(
        group = Group(
            id = GROUP,
            title = "Семья",
            photoVersion = null,
            myRole = role,
            myMemberId = "m1",
            joinApproval = false,
            muted = false,
            memberCount = 1,
            createdAt = CREATED_AT,
            disappearS = timer,
        ),
        members = listOf(
            GroupMember("m1", role, contactId = null, me = true, avatarVersion = null, devices = listOf(DEVICE_NO)),
        ),
    )

    /** Значения тестов. */
    private companion object {
        /** id группы в протоколе. */
        const val GROUP = "g1"

        /** Ключ чата группы в истории. */
        const val GROUP_CHAT = "g:g1"

        /** Время создания группы, секунды Unix. */
        const val CREATED_AT = 1_700_000_000L

        /** Номер устройства участника: ключи лежат на одном телефоне. */
        const val DEVICE_NO = 1
    }
}
