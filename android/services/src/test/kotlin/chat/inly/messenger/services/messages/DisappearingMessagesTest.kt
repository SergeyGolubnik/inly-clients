/*
 * DisappearingMessagesTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что проверяет: исчезающие сообщения (C-0068, ADR-075): срок — от `created_at` сервера, правка срок не меняет;
 * истёкшее стирается целиком (с файлом и закрепом) при открытии чата и будильником; уже истёкшее и неизвестное
 * сервисное в историю не попадают, но квитанцию получают; таймер чата — по последней строке `svc: "dt"`, очистка чата
 * его не теряет; отправка ставит `dt`, своё истекает от времени сервера; строка таймера группы — локальная.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.groups.GroupChat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Тесты исчезающих сообщений. */
@OptIn(ExperimentalCoroutinesApi::class)
class DisappearingMessagesTest {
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
    fun `срок от времени сервера, правка не меняет, при открытии чата истёкшее стирается`() = runTest(dispatcher) {
        val now = rig.clock.seconds
        val item = incomingItem("m1", 1, createdAt = now - 10).copy(disappearS = DAY, attachment = photo())
        rig.backend.pages += onePage(item)
        rig.service.sync()
        runCurrent()
        assertEquals(now - 10 + DAY, rig.store.message(CHAT, "m1")?.expiresAt)

        // Правка без `dt` (PATCH) — срок прежний.
        rig.backend.pages += onePage(item.copy(seq = 2, text = "правка", disappearS = null, editedAt = now))
        rig.service.sync()
        runCurrent()
        assertEquals(now - 10 + DAY, rig.store.message(CHAT, "m1")?.expiresAt)

        // Файл и закреп есть; через сутки при открытии чата — ни сообщения, ни файла, ни закрепа.
        rig.store.update(CHAT, "m1") { it.copy(attachment = it.attachment?.copy(localFile = "f1")) }
        rig.files.stored["f1"] = byteArrayOf(1)
        rig.prefs.setPinnedMessage(CHAT, "m1", pinned = true)
        rig.clock.seconds = now + DAY
        rig.service.openChat(CHAT)
        runCurrent()
        assertNull(rig.store.message(CHAT, "m1"))
        assertTrue(rig.files.stored.isEmpty())
        assertTrue(rig.prefs.prefs.value.pinnedMessages[CHAT].orEmpty().isEmpty())
    }

    @Test
    fun `уже истёкшее и неизвестное сервисное — мимо истории, но с квитанцией`() = runTest(dispatcher) {
        val now = rig.clock.seconds
        val old = incomingItem("m1", 1, createdAt = now - 2 * DAY).copy(disappearS = DAY)
        val unknown = incomingItem("m2", 2, text = null).copy(skipped = true)
        val fresh = incomingItem("m3", 3, createdAt = now).copy(disappearS = DAY)
        rig.backend.pages += MessageFeedPage(listOf(old, unknown, fresh), next = 3, more = false)
        rig.service.sync()
        runCurrent()
        assertEquals(listOf("m3"), rig.store.messages(CHAT).map { it.id })
        val acked = rig.backend.acks.flatMap { it.ids }
        assertTrue(acked.containsAll(listOf("m1", "m2", "m3")))
        // Будильник ждёт m3 по часам теста, которые стоят: область — закрыть до конца runTest.
        rig.close()
    }

    @Test
    fun `будильник стирает в срок, пока приложение открыто`() = runTest(dispatcher) {
        val now = rig.clock.seconds
        rig.backend.pages += onePage(incomingItem("m1", 1, createdAt = now).copy(disappearS = DAY))
        rig.service.sync()
        runCurrent()
        rig.clock.seconds = now + DAY
        advanceTimeBy(DAY * 1_000L + 1)
        runCurrent()
        assertTrue(rig.store.messages(CHAT).isEmpty())
    }

    @Test
    fun `таймер личного чата — последняя строка svc, отправка ставит dt, своё истекает от времени сервера`() =
        runTest(dispatcher) {
            assertEquals(0, rig.service.disappearTimer(CHAT))
            assertNull(rig.service.setDisappearTimer(CHAT, WEEK))
            val service = rig.backend.sent.single()
            assertEquals(WEEK, service.disappearSet)
            assertEquals(WEEK, rig.service.disappearTimer(CHAT))

            rig.backend.sendResult = { SentMessage("s-${it.clientId}", 2, "en", createdAt = 500) }
            assertNull(rig.service.send("привет", CHAT))
            val text = rig.backend.sent.last()
            assertEquals(WEEK, text.disappearS)
            val mine = rig.store.messages(CHAT).last()
            assertEquals(500L + WEEK, mine.expiresAt)

            // Очистка чата строку таймера оставляет.
            rig.service.clearChat(CHAT)
            assertEquals(WEEK, rig.service.disappearTimer(CHAT))
            assertEquals(1, rig.store.messages(CHAT).size)

            // Выключить — сервисное с 0, новое сообщение без срока.
            assertNull(rig.service.setDisappearTimer(CHAT, 0))
            assertEquals(0, rig.service.disappearTimer(CHAT))
            assertNull(rig.service.send("без срока", CHAT))
            assertNull(rig.backend.sent.last().disappearS)
            rig.close()
        }

    @Test
    fun `своя строка таймера с другого устройства попадает в ленту`() = runTest(dispatcher) {
        val item = outgoingItem("m1", "k1", 1).copy(disappearSet = DAY)
        rig.backend.pages += onePage(item)
        rig.service.sync()
        runCurrent()
        assertEquals(DAY, rig.service.disappearTimer(CHAT))
        assertTrue(rig.store.messages(CHAT).single().isService)
        assertTrue(!rig.store.messages(CHAT).single().isUnread)
    }

    @Test
    fun `строка таймера группы — локальная, таймер группы — из каталога`() = runTest(dispatcher) {
        val key = GroupChat.key("g1")
        rig.store.noteGroupTimer(GroupTimerChange("g1", WEEK, "m-ann", mine = false), now = 10)
        val line = rig.store.messages(key).single()
        assertEquals(WEEK, line.disappearSet)
        assertEquals("m-ann", line.senderMemberId)
        assertEquals(5, rig.store.chatTimer(key) { 5 })
    }

    private companion object {
        const val DAY = 86_400
        const val WEEK = 604_800
    }
}
