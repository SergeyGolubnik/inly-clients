/*
 * GroupCallViewModelTest.kt
 * Inly Android · Features · Тесты · Групповой звонок
 *
 * Что делает: проверяет экран группового звонка (C-0071): плитки сетки — я первым и участники с метками моих контактов,
 * до шести плиток; название группы и число участников; фаза входа и конец звонка (окно закрывается); кнопки микрофона,
 * камеры, смены камеры и выхода зовут движок; отказы «В звонке уже 6 человек» и «Не удалось подключиться».
 * Зачем: ADR-078 п.8 (сетка до 2×3) и Ф4 ТЗ H-0096: ошибка в плитках или в кнопках оставляет человека без звонка,
 * а юнит-тесты — единственная проверка вёрстки в этом проекте.
 * Связи: GroupCallViewModel; фейки — FakeGroupCalls (свой файл), FakeChatGroups (чат),
 * FakeCommunicationPreferences (:services).
 */

package chat.inly.messenger.features.communication.groupcall

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.FakeChatGroups
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.groupcall.GroupCallInfo
import chat.inly.messenger.services.groupcall.GroupCallParticipant
import chat.inly.messenger.services.groupcall.GroupCallState
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.testing.FakeCommunicationPreferences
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты экрана группового звонка. */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupCallViewModelTest {
    /** Звонки под тестом: состояние и журнал вызовов. */
    private val calls = FakeGroupCalls()

    /** Группы: одна группа под проверкой. */
    private val groups = FakeChatGroups()

    /** Метки контактов. */
    private val preferences = FakeCommunicationPreferences()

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

    /** Плитки: я первым, за мной участники — метка моего контакта, иначе «Участник»; название группы и число людей. */
    @Test
    fun tilesShowMeFirstThenParticipants() = runTest {
        // Дано: группа «Семья», я в звонке с двумя участниками — мой контакт Боб и незнакомый.
        groups.entry = entry()
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, labels = mapOf(CONTACT to "Боб"))
        calls.mutableState.value = live(
            participants = listOf(participant("m2:1", "m2"), participant("m3:1", "m3")),
        )

        // Когда: экран собран.
        val model = model().also { collect(it) }
        val state = model.uiState.value

        // Тогда: моя плитка, затем Боб с инициалами и незнакомый «Участник».
        assertEquals(
            listOf(
                UiText.Res(R.string.groupCall_youAndroid),
                UiText.Raw("Боб"),
                UiText.Res(R.string.groups_member_unknown),
            ),
            state.tiles.map { it.name },
        )
        assertNull(state.tiles.first().identity)
        assertEquals("m2:1", state.tiles[1].identity)
        assertEquals("Б", state.tiles[1].initials)
        assertEquals(UiText.Raw(GROUP_TITLE), state.groupName)
        assertEquals(3, state.memberCount)
        assertFalse(state.closed)
    }

    /** В сетке не больше шести плиток: я и пятеро участников, даже если в звонке кто-то ещё. */
    @Test
    fun gridStopsAtRoomLimit() = runTest {
        // Дано: группа и шесть участников кроме меня.
        groups.entry = entry()
        calls.mutableState.value = live(
            participants = (2..7).map { participant("m$it:1", "m$it") },
        )

        // Когда: экран собран.
        val model = model().also { collect(it) }

        // Тогда: шесть плиток — я и пятеро; число людей в шапке — все семь.
        assertEquals(GroupCallInfo.MAX, model.uiState.value.tiles.size)
        assertEquals(7, model.uiState.value.memberCount)
    }

    /** Вход: «Подключение…», моя плитка одна; конец звонка — окно закрывается. */
    @Test
    fun connectingAndClosedFollowPhase() = runTest {
        // Дано: вход в комнату.
        groups.entry = entry()
        calls.mutableState.value = GroupCallState(phase = GroupCallState.Phase.CONNECTING, call = call())

        // Когда: экран собран.
        val model = model().also { collect(it) }

        // Тогда: подключение, одна плитка — моя; микрофон не показан выключенным (включится при входе, C-0074).
        assertTrue(model.uiState.value.connecting)
        assertEquals(1, model.uiState.value.tiles.size)
        assertTrue(model.uiState.value.micOn)
        assertFalse(model.uiState.value.closed)

        // Когда: звонок кончился.
        calls.mutableState.value = calls.mutableState.value.copy(phase = GroupCallState.Phase.ENDED)

        // Тогда: окну пора закрываться.
        assertTrue(model.uiState.value.closed)
    }

    /** Прошлый звонок оставил ENDED с ошибкой: новое окно не закрывается и старую ошибку не показывает. */
    @Test
    fun previousEndDoesNotCloseNewWindow() = runTest {
        // Дано: прошлый вход отказал.
        calls.mutableState.value = GroupCallState(phase = GroupCallState.Phase.ENDED, error = FULL)

        // Когда: окно открыто для нового входа.
        val model = model().also { collect(it) }

        // Тогда: окно живо, сообщения нет.
        assertFalse(model.uiState.value.closed)
        assertNull(model.uiState.value.error)

        // Когда: новый вход начался и кончился.
        calls.mutableState.value = GroupCallState(phase = GroupCallState.Phase.CONNECTING)
        calls.mutableState.value = GroupCallState(phase = GroupCallState.Phase.ENDED)

        // Тогда: окно закрывается.
        assertTrue(model.uiState.value.closed)
    }

    /** Отказ и повторный запрос не меняют подсветку, выбор микрофона и состав. */
    @Test
    fun speakerFollowsConfirmedRouteOnly() = runTest {
        // Во время входа управление маршрутом ещё не доступно.
        val model = model().also { collect(it) }
        model.onToggleSpeaker()
        assertTrue(calls.calls.isEmpty())
        calls.mutableState.value = live()
        calls.succeeds = false
        assertFalse(model.onToggleSpeaker())
        calls.succeeds = true
        assertTrue(model.onToggleSpeaker())
        assertFalse(model.uiState.value.speakerOn)
        calls.mutableState.value = live(listOf(participant("m2:1", "m2"))).copy(speakerOn = true)
        assertTrue(model.uiState.value.speakerOn)
        assertFalse(model.uiState.value.micOn)
        assertTrue(model.onToggleSpeaker())
        calls.mutableState.value = live()
        assertFalse(model.uiState.value.speakerOn)
        assertEquals(List(3) { "speaker $CALL" }, calls.calls)
    }

    /** Кнопки зовут движок: микрофон, камера, смена камеры и выход. */
    @Test
    fun controlsCallEngine() = runTest {
        // Дано: микрофон и камера выключены, я в звонке.
        groups.entry = entry()
        calls.mutableState.value = live()

        // Когда: включён микрофон, включена камера, сменена камера и нажато «Выйти».
        val model = model().also { collect(it) }
        model.onToggleMicrophone()
        model.onToggleCamera()
        model.onSwitchCamera()
        model.onLeave()

        // Тогда: движок получил всё по порядку, звонок кончился.
        assertEquals(listOf("mic true", "camera true", "switchCamera", "leave"), calls.calls)
        assertTrue(model.uiState.value.closed)
    }

    /** Отказ «в звонке уже 6 человек» — своё сообщение, другой отказ — «Не удалось подключиться». */
    @Test
    fun failuresShowTheirMessages() = runTest {
        // Дано: окно открыто, вход начат.
        val full = model().also { collect(it) }

        // Когда: комната заполнена.
        calls.mutableState.value = GroupCallState(phase = GroupCallState.Phase.ENDED, error = FULL)

        // Тогда: «В звонке уже 6 человек».
        assertEquals(UiText.Res(R.string.groupCall_fullAndroid), full.uiState.value.error)

        // Когда: комната не подключилась.
        calls.mutableState.value = GroupCallState(phase = GroupCallState.Phase.ENDED, error = CONNECT_FAILED)

        // Тогда: «Не удалось подключиться к звонку».
        assertEquals(UiText.Res(R.string.groupCall_failedAndroid), full.uiState.value.error)

        // Когда: звонок кончился сам, а не отказал.
        calls.mutableState.value = GroupCallState(phase = GroupCallState.Phase.ENDED, error = ENDED)

        // Тогда: сообщения нет — это не отказ.
        assertNull(full.uiState.value.error)
    }

    /** Экран группового звонка над фейками. */
    private fun model(): GroupCallViewModel = GroupCallViewModel(calls, groups, preferences)

    /** Подписка на состояние: без неё `stateIn` не собирает потоки. */
    private fun TestScope.collect(model: GroupCallViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
    }

    /** Звонок группы «Семья» в комнате; микрофон выключен — кнопка включает его. */
    private fun live(participants: List<GroupCallParticipant> = emptyList()) = GroupCallState(
        phase = GroupCallState.Phase.LIVE,
        call = call(),
        identity = "m1:1",
        participants = participants,
        micOn = false,
    )

    /** Звонок группы «Семья»: участники — m1 (я) и m2. */
    private fun call() = GroupCallInfo(
        id = CALL,
        groupId = GROUP,
        video = false,
        startedBy = MEMBER,
        startedAt = STARTED_AT,
        ended = false,
        participants = listOf(MEMBER),
    )

    /** Участник комнаты [identity] из участника группы [member]. */
    private fun participant(identity: String, member: String) = GroupCallParticipant(
        identity = identity,
        memberId = member,
        speaking = false,
        micOn = true,
        cameraOn = false,
        secured = true,
    )

    /** Участник [id]; [contactId] — моя строка контакта, если он мой контакт. */
    private fun member(id: String, contactId: String? = null, me: Boolean = false) =
        GroupMember(id, GroupRole.MEMBER, contactId = contactId, me = me, avatarVersion = null, devices = listOf(1))

    /** Группа «Семья»: m1 — я, m2 — мой контакт Боб, m3 — незнакомый. */
    private fun entry() = GroupEntry(
        group = Group(
            id = GROUP,
            title = GROUP_TITLE,
            photoVersion = null,
            myRole = GroupRole.MEMBER,
            myMemberId = MEMBER,
            joinApproval = false,
            muted = false,
            memberCount = 3,
            createdAt = STARTED_AT,
        ),
        members = listOf(member(MEMBER, me = true), member("m2", contactId = CONTACT), member("m3")),
    )

    /** Значения тестов. */
    companion object {
        /** id группы. */
        const val GROUP = "g1"

        /** id звонка. */
        const val CALL = "c-1"

        /** Мой `member_id`. */
        const val MEMBER = "m1"

        /** Мой контакт Боб — участник группы. */
        const val CONTACT = "chat-2"

        /** Название группы. */
        const val GROUP_TITLE = "Семья"

        /** Время звонка, секунды. */
        const val STARTED_AT = 1_700_000_000L

        /** Комната заполнена. */
        const val FULL = "group_call_full"

        /** Не подключились к комнате. */
        const val CONNECT_FAILED = "connect"

        /** Звонок кончился. */
        const val ENDED = "group_call_ended"
    }
}
