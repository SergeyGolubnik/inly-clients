/*
 * PollsTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что проверяет: опросы в группах (C-0070, ADR-077): голоса — мимо ленты и с квитанцией, итог — последний голос
 * участника, номера чистятся, отзыв; закрыть может только автор, после закрытия голоса не принимаются; голос раньше
 * опроса ждёт его; своя отправка опроса и голоса (silent, итог по времени сервера); опрос переживает запись истории.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatPoll
import chat.inly.messenger.models.messages.PollAction
import chat.inly.messenger.models.messages.PollBallot
import chat.inly.messenger.services.messages.history.MessageRow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Тесты опросов. */
@OptIn(ExperimentalCoroutinesApi::class)
class PollsTest {
    /** Временная папка. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Диспетчер теста. */
    private val dispatcher = StandardTestDispatcher()

    /** Сервис над фейками. */
    private val rig by lazy { MessagesRig(folder.root, dispatcher) }

    /** Останавливает область теста. */
    @After
    fun tearDown() {
        rig.close()
    }

    @Test
    fun `голоса мимо ленты, итог — последний голос, закрыть может только автор`() = runTest(dispatcher) {
        val poll = groupItem("p1", 1, member = "anya").copy(text = "📊 Куда?", poll = POLL)
        val votes = listOf(
            vote("v1", 2, member = "borya", choices = listOf(1)),
            vote("v2", 3, member = "vera", choices = listOf(0, 1, 9)),
            vote("v3", 4, member = "borya", choices = listOf(2)),
            // Старый голос после нового (порядок по времени сервера) — не меняет.
            vote("v4", 5, member = "borya", choices = listOf(0), createdAt = 1),
            close("c1", 6, member = "borya"),
        )
        rig.backend.pages += MessageFeedPage(listOf(poll) + votes, next = 6, more = false)
        rig.service.sync()
        runCurrent()
        assertEquals(listOf("p1"), rig.store.messages(GROUP).map { it.id })
        val result = rig.store.message(GROUP, "p1")!!.poll!!
        assertEquals(listOf(2), result.choicesOf("borya"))
        assertEquals("одиночный опрос — один вариант, лишние номера мимо", listOf(0), result.choicesOf("vera"))
        assertEquals(listOf(1, 0, 1), result.counts)
        assertFalse("чужое закрытие не действует", result.closed)
        assertTrue(rig.backend.acks.flatMap { it.ids }.containsAll(listOf("v1", "v2", "v3", "v4", "c1")))

        rig.backend.pages += MessageFeedPage(
            listOf(close("c2", 7, member = "anya"), vote("v5", 8, member = "vera", choices = listOf(2))),
            next = 8,
            more = false,
        )
        rig.service.sync()
        runCurrent()
        val closed = rig.store.message(GROUP, "p1")!!.poll!!
        assertTrue(closed.closed)
        assertEquals("после закрытия голос не принимается", listOf(0), closed.choicesOf("vera"))
        assertEquals(1, rig.store.messages(GROUP).count { !it.isService })
    }

    @Test
    fun `голос раньше опроса ждёт его, отзыв убирает из итога`() = runTest(dispatcher) {
        rig.backend.pages += onePage(vote("v1", 1, member = "borya", choices = listOf(1)))
        rig.service.sync()
        runCurrent()
        assertTrue(rig.store.messages(GROUP).isEmpty())
        val poll = groupItem("p1", 2, member = "anya", createdAt = 0).copy(text = "📊 Куда?", poll = POLL)
        rig.backend.pages += onePage(poll)
        rig.service.sync()
        runCurrent()
        assertEquals(listOf(1), rig.store.message(GROUP, "p1")!!.poll!!.choicesOf("borya"))
        rig.backend.pages += onePage(vote("v2", 3, member = "borya", choices = emptyList()))
        rig.service.sync()
        runCurrent()
        val result = rig.store.message(GROUP, "p1")!!.poll!!
        assertEquals(0, result.voters)
        assertEquals(listOf(0, 0, 0), result.counts)
    }

    @Test
    fun `свой опрос и голос — silent, итог по времени сервера, опрос в записи истории`() = runTest(dispatcher) {
        rig.backend.sendResult = { SentMessage("srv-${it.clientId}", seq = 10, targetLanguage = null, createdAt = 500) }
        val options = listOf("Море", " ", "Горы")
        assertNull(rig.service.sendPoll(" Куда? ", options, multi = true, anon = true, contactId = GROUP))
        val request = rig.backend.sent.single()
        assertEquals("📊 Куда?", request.text)
        assertEquals(listOf("Море", "Горы"), request.poll?.options)
        assertFalse(request.silent)
        val mine = rig.store.messages(GROUP).single()
        assertTrue(mine.poll!!.anon)

        assertNull(rig.service.vote(GROUP, mine.id, listOf(1, 0, 7), myMemberId = "me"))
        val ballot = rig.backend.sent.last()
        assertTrue(ballot.silent)
        assertEquals(mine.id, ballot.pollId)
        assertEquals(listOf(0, 1), ballot.choices)
        assertEquals("голос строки не даёт", 1, rig.store.messages(GROUP).size)
        assertEquals(PollBallot(listOf(0, 1), 500, 10), rig.store.message(GROUP, mine.id)!!.poll!!.ballots["me"])

        assertNull(rig.service.closePoll(GROUP, mine.id, myMemberId = "me"))
        assertNull(rig.backend.sent.last().choices)
        assertTrue(rig.store.message(GROUP, mine.id)!!.poll!!.closed)
        // Закрытый — голос не уходит.
        val count = rig.backend.sent.size
        rig.service.vote(GROUP, mine.id, listOf(0), myMemberId = "me")
        assertEquals(count, rig.backend.sent.size)

        val stored = StoredMessage.of(rig.store.message(GROUP, mine.id)!!).toModel()
        assertEquals(rig.store.message(GROUP, mine.id)!!.poll, stored.poll)
        val row = MessageRow.of(StoredMessage.of(stored)).toStored().toModel()
        assertEquals(stored, row.copy(delivery = stored.delivery))
    }

    @Test
    fun `кривой опрос и опрос в личном чате не отправляются`() = runTest(dispatcher) {
        rig.service.sendPoll("Куда?", listOf("Один"), multi = false, anon = false, contactId = GROUP)
        rig.service.sendPoll("", listOf("А", "Б"), multi = false, anon = false, contactId = GROUP)
        rig.service.sendPoll("Куда?", listOf("А", "Б"), multi = false, anon = false, contactId = CHAT)
        assertTrue(rig.backend.sent.isEmpty())
        assertTrue(ChatPoll.isValid("Куда?", listOf("А", "Б")))
        val poll = POLL.voted("x", PollBallot(listOf(1), 5, 1))
        val same = poll.voted("x", PollBallot(listOf(2), 5, 1))
        assertEquals("тот же голос (время и курсор) — без изменений", poll, same)
        assertNull(PollAction("p", "m", null).ballot)
    }

    private companion object {
        /** Чат группы. */
        val GROUP = GroupChat.key("g1")

        /** Опрос из примеров. */
        val POLL = ChatPoll("Куда?", listOf("Море", "Горы", "Дача"))

        /** Сообщение группы [id] от участника [member]. */
        fun groupItem(id: String, seq: Long, member: String, createdAt: Long = seq): MessageFeedItem =
            incomingItem(id, seq, createdAt = createdAt).copy(contactId = GROUP, senderMemberId = member)

        /** Голос участника [member]. */
        fun vote(
            id: String,
            seq: Long,
            member: String,
            choices: List<Int>,
            createdAt: Long = seq,
        ): MessageFeedItem =
            groupItem(id, seq, member, createdAt).copy(
                text = null,
                skipped = true,
                pollAction = PollAction("p1", member, PollBallot(choices, createdAt, seq)),
            )

        /** Закрытие опроса участником [member]. */
        fun close(id: String, seq: Long, member: String): MessageFeedItem =
            groupItem(id, seq, member).copy(text = null, skipped = true, pollAction = PollAction("p1", member, null))
    }
}
