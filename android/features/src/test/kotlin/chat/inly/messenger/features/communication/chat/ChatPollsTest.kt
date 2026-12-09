/*
 * ChatPollsTest.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: проверяет опросы группы (C-0070): «Создать опрос» уходит в сервис и закрывает лист, строка ленты несёт
 * карточку с долями по голосам, одиночный выбор голосует сразу, отзыв голоса идёт пустым списком, закрытый опрос не
 * принимает голос, чужой опрос не закрывается автором, в анонимном опросе нет списка проголосовавших, а закрытие
 * спрашивает подтверждение.
 * Зачем: голоса — тихие сервисные сообщения, итог считают клиенты (ADR-077), поэтому ошибка в долях, в правах или в
 * лишнем голосе видна всем участникам группы.
 * Связи: ChatViewModel, ChatPolls, ChatRowBuilder; фейки — ChatRig (сообщения :services) и FakeChatGroups (свой файл).
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.ChatPoll
import chat.inly.messenger.models.messages.PollBallot
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.messages.MessagesState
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты опросов групп. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatPollsTest {
    /** Чат под тестом: сообщения, контакты и метки из фейков. */
    private val rig = ChatRig()

    /** Группы: одна группа под проверкой. */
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

    /** (а) «Создать опрос» уходит в сервис с вопросом и вариантами, лист закрывается. */
    @Test
    fun createPollSendsAndClosesSheet() = runTest {
        // Дано: группа и открытый лист создания опроса.
        groups.entry = entry()
        // Модель чата группы под тестом.
        val model = model().also { collect(it) }
        model.polls.onPollCreate()
        assertTrue(model.uiState.value.pollSheet)
        assertTrue(model.uiState.value.pollAvailable)

        // Когда: опрос заполнен и отправлен.
        model.polls.onPollSend("Куда?", listOf("Море", "Горы"), multi = false, anon = true)

        // Тогда: сервис получил опрос, лист закрыт.
        assertEquals(
            listOf("sendPoll:$GROUP_CHAT:Куда?:Море|Горы:false:true"),
            rig.messages.calls.filter { it.startsWith("sendPoll") },
        )
        assertFalse(model.uiState.value.pollSheet)
    }

    /** (б) Строка ленты опроса несёт карточку, доли считаются от проголосовавших: 2 голоса из 3 — 67%. */
    @Test
    fun rowShowsShareOfVotes() = runTest {
        // Дано: опрос из трёх вариантов и три голоса — два за первый, один за второй.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(GROUP_CHAT to listOf(pollMessage(id = "m10", poll = poll()))),
        )
        groups.entry = entry()

        // Когда: лента собрана.
        val model = model().also { collect(it) }

        // Тогда: опрос в строке, у первого варианта 67%, у второго 33%, третий пуст.
        val card = checkNotNull(row(model, "m10").poll)
        assertEquals("Куда?", card.question)
        assertEquals(3, card.votersCount)
        assertEquals(67, card.options[0].percent)
        assertEquals(33, card.options[1].percent)
        assertEquals(0, card.options[2].percent)
    }

    /** (в) Одиночный выбор голосует сразу: касание варианта уходит номером варианта. */
    @Test
    fun singleChoiceVotesAtOnce() = runTest {
        // Дано: чужой опрос в группе.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(GROUP_CHAT to listOf(pollMessage(id = "m10", poll = poll()))),
        )
        groups.entry = entry()

        // Когда: я голосую за второй вариант.
        val model = model().also { collect(it) }
        model.polls.onPollVote("m10", listOf(1))

        // Тогда: голос ушёл в сервис номером варианта.
        assertEquals(listOf("vote:m10:1"), rig.messages.calls.filter { it.startsWith("vote") })
    }

    /** (в) «Отменить голос» — пустой список вариантов: голос отозван. */
    @Test
    fun retractSendsEmptyBallot() = runTest {
        // Дано: опрос, где мой голос уже записан.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(
                GROUP_CHAT to listOf(pollMessage(id = "m10", poll = poll(ballots = mapOf("m1" to ballot(listOf(0)))))),
            ),
        )
        groups.entry = entry()
        // Модель чата группы под тестом.
        val model = model().also { collect(it) }

        // Когда: голос отозван.
        model.polls.onPollRetract("m10")

        // Тогда: сервис получил пустой список — отзыв.
        assertEquals(listOf("vote:m10:"), rig.messages.calls.filter { it.startsWith("vote") })
        assertTrue(row(model, "m10").canRetractPoll)
    }

    /** (г) Закрытый опрос не принимает голос; чужой закрыть нельзя, свой открытый — можно. */
    @Test
    fun closedPollIsReadOnly() = runTest {
        // Дано: закрытый чужой опрос и свой открытый.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(
                GROUP_CHAT to listOf(
                    pollMessage(id = "m10", poll = poll(closed = true)),
                    pollMessage(id = "s1", poll = poll(), outgoing = true, sender = "m1"),
                ),
            ),
        )
        groups.entry = entry()

        // Когда: лента собрана.
        val model = model().also { collect(it) }

        // Тогда: голосовать негде, закрыть свой можно, чужой — нет.
        assertFalse(checkNotNull(row(model, "m10").poll).canVote)
        assertTrue(checkNotNull(row(model, "s1").poll).canVote)
        assertFalse(row(model, "m10").canClosePoll)
        assertTrue(row(model, "s1").canClosePoll)
    }

    /** (д) В анонимном опросе списка проголосовавших нет, в обычном — есть, с именами. */
    @Test
    fun anonymousPollHasNoVotersList() = runTest {
        // Дано: анонимный опрос и обычный, в каждом голос участника m2.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(
                GROUP_CHAT to listOf(
                    pollMessage(id = "m10", poll = poll(anon = true)),
                    pollMessage(id = "m11", poll = poll()),
                ),
            ),
        )
        groups.entry = entry()
        // Модель чата группы под тестом.
        val model = model().also { collect(it) }

        // Когда: касание числа голосов в анонимном опросе.
        model.polls.onPollVoters("m10")

        // Тогда: листа нет.
        assertNull(model.uiState.value.pollVoters)

        // Когда: касание числа голосов в обычном опросе.
        model.polls.onPollVoters("m11")

        // Тогда: лист с вариантами и именем проголосовавшего.
        assertNotNull(model.uiState.value.pollVoters)
        assertEquals("Куда?", model.uiState.value.pollVoters?.question)
    }

    /** (е) Закрытие спрашивает подтверждение и уходит только после него. */
    @Test
    fun closeAsksConfirmationFirst() = runTest {
        // Дано: свой открытый опрос.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(GROUP_CHAT to listOf(pollMessage(id = "s1", poll = poll(), outgoing = true, sender = "m1"))),
        )
        groups.entry = entry()
        // Модель чата группы под тестом.
        val model = model().also { collect(it) }

        // Когда: «Закрыть опрос» — сначала вопрос.
        model.polls.onPollClose("s1")
        assertEquals("s1", model.uiState.value.pollCloseConfirm)
        assertTrue(rig.messages.calls.none { it.startsWith("closePoll") })

        // Когда: закрытие подтверждено.
        model.polls.onPollCloseConfirm()

        // Тогда: закрытие ушло в сервис, вопрос закрыт.
        assertEquals(listOf("closePoll:s1"), rig.messages.calls.filter { it.startsWith("closePoll") })
        assertNull(model.uiState.value.pollCloseConfirm)
    }

    /** Чат группы над фейками. */
    private fun model(): ChatViewModel = ChatViewModel(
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

    /** Строка ленты сообщения [id]. */
    private fun row(model: ChatViewModel, id: String) =
        model.uiState.value.entries.filterIsInstance<ChatEntry.Message>().first { it.row.id == id }.row

    /** Сообщение с опросом [poll]; [sender] — участник группы, отправивший его. */
    private fun pollMessage(
        id: String,
        poll: ChatPoll,
        outgoing: Boolean = false,
        sender: String = "m2",
    ) = ChatMessage(
        id = id,
        clientId = id,
        contactId = GROUP_CHAT,
        outgoing = outgoing,
        text = ChatPoll.TEXT_PREFIX + poll.question,
        createdAt = CREATED_AT,
        senderMemberId = sender,
        poll = poll,
    )

    /** Опрос «Куда?»: три варианта, по умолчанию три голоса — два за первый и один за второй. */
    private fun poll(
        anon: Boolean = false,
        closed: Boolean = false,
        ballots: Map<String, PollBallot> = defaultBallots(),
    ) = ChatPoll(
        question = "Куда?",
        options = listOf("Море", "Горы", "Дача"),
        anon = anon,
        closed = closed,
        ballots = ballots,
    )

    /** Голоса по умолчанию: m2 и m3 — за море, m4 — за горы. */
    private fun defaultBallots(): Map<String, PollBallot> = mapOf(
        "m2" to ballot(listOf(0)),
        "m3" to ballot(listOf(0)),
        "m4" to ballot(listOf(1)),
    )

    /** Голос за варианты [choices] в одно и то же время сервера. */
    private fun ballot(choices: List<Int>) = PollBallot(choices, at = CREATED_AT, seq = CREATED_AT)

    /** Участник [id] с ролью [role]; [contactId] — моя строка контакта, если он мой контакт. */
    private fun member(id: String, role: GroupRole, contactId: String? = null, me: Boolean = false) =
        GroupMember(id, role, contactId = contactId, me = me, avatarVersion = null, devices = listOf(1))

    /** Группа «Семья»: m1 — я, m2 — мой контакт Боб, m3 и m4 — незнакомые. */
    private fun entry() = GroupEntry(
        group = Group(
            id = GROUP,
            title = GROUP_TITLE,
            photoVersion = null,
            myRole = GroupRole.MEMBER,
            myMemberId = "m1",
            joinApproval = false,
            muted = false,
            memberCount = MEMBERS,
            createdAt = CREATED_AT,
        ),
        members = listOf(
            member("m1", GroupRole.MEMBER, me = true),
            member("m2", GroupRole.MEMBER, contactId = ChatRig.OTHER),
            member("m3", GroupRole.MEMBER),
            member("m4", GroupRole.MEMBER),
        ),
    )

    /** Значения тестов. */
    private companion object {
        /** id группы в протоколе. */
        const val GROUP = "g1"

        /** Ключ чата группы в истории. */
        const val GROUP_CHAT = "g:g1"

        /** Название группы. */
        const val GROUP_TITLE = "Семья"

        /** Участников по данным сервера. */
        const val MEMBERS = 3

        /** Время сообщений теста, секунды. */
        const val CREATED_AT = 1_700_000_000L
    }
}
