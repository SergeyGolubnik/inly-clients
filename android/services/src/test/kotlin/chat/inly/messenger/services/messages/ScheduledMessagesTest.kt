/*
 * ScheduledMessagesTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что проверяет: отложенные сообщения (C-0069, ADR-076): `deliver_at` уходит в запрос, до доставки своё —
 * «Запланировано» и не исчезает; перенос и «отправить сейчас»; доставка по ленте ставит время сервера
 * и запускает срок исчезающего;
 * повтор отложенного, чьё время прошло, уходит сразу; ошибки сервера — свои коды.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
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

/** Тесты отложенных сообщений. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScheduledMessagesTest {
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
    fun `отложенное уходит с deliver_at, до доставки — запланировано и не исчезает`() = runTest(dispatcher) {
        val at = rig.clock.seconds + HOUR
        // Таймер чата — до подмены ответа: у сервисного свой id.
        rig.service.setDisappearTimer(CHAT, DAY)
        rig.backend.sendResult = { SentMessage("s1", 2, null, createdAt = 500, deliverAt = it.deliverAt) }
        assertNull(rig.service.sendLater("С днём рождения!", CHAT, at))
        assertEquals(at, rig.backend.sent.last().deliverAt)
        val mine = rig.store.message(CHAT, "s1")!!
        assertTrue(mine.isScheduled)
        assertEquals(at, mine.deliverAt)
        assertNull("до доставки срок не идёт", mine.expiresAt)

        // Своя запись ленты, пока не доставлено, — тоже без срока.
        rig.backend.pages += onePage(outgoingItem("s1", mine.clientId!!, 3).copy(createdAt = 500, deliverAt = at))
        rig.service.sync()
        runCurrent()
        assertTrue(rig.store.message(CHAT, "s1")!!.isScheduled)
        assertNull(rig.store.message(CHAT, "s1")!!.expiresAt)

        // Сервер доставил: время — его, срок — от доставки.
        rig.backend.pages += onePage(outgoingItem("s1", mine.clientId!!, 4).copy(createdAt = at))
        rig.service.sync()
        runCurrent()
        val sent = rig.store.message(CHAT, "s1")!!
        assertFalse(sent.isScheduled)
        assertEquals(at, sent.createdAt)
        assertEquals(at + DAY, sent.expiresAt)
        // Будильник исчезающих взведён — остановить до конца runTest (ERR-0110).
        rig.close()
    }

    @Test
    fun `перенос и отправить сейчас`() = runTest(dispatcher) {
        val at = rig.clock.seconds + HOUR
        rig.backend.sendResult = { SentMessage("s1", 2, null, createdAt = 500, deliverAt = it.deliverAt) }
        rig.service.sendLater("позже", CHAT, at)

        assertNull(rig.service.reschedule("s1", CHAT, at + HOUR))
        assertEquals("s1" to at + HOUR, rig.backend.schedules.last())
        assertEquals(at + HOUR, rig.store.message(CHAT, "s1")!!.deliverAt)

        assertNull(rig.service.reschedule("s1", CHAT, null))
        val now = rig.store.message(CHAT, "s1")!!
        assertFalse(now.isScheduled)
        assertEquals(900L, now.createdAt)

        // Уже отправленное не переносится.
        assertEquals(MessageFailure.NOT_FOUND, rig.service.reschedule("s1", CHAT, at))
    }

    @Test
    fun `ошибки сервера — свои коды, повтор отложенного в прошлом уходит сразу`() = runTest(dispatcher) {
        val at = rig.clock.seconds + HOUR
        rig.backend.sendFailure = BackendError.Http(400, BackendErrorCode.BAD_DELIVER_AT, "окно")
        assertEquals(MessageFailure.BAD_DELIVER_AT, rig.service.sendLater("x", CHAT, at))
        val failed = rig.store.messages(CHAT).single()
        rig.backend.sendFailure = null

        // Время прошло — повтор без deliver_at.
        rig.store.update(CHAT, failed.clientId!!) { it.copy(deliverAt = rig.clock.seconds + 10) }
        assertNull(rig.service.retry(failed.clientId!!, CHAT))
        assertNull(rig.backend.sent.last().deliverAt)
        assertFalse(rig.store.messages(CHAT).single().isScheduled)
    }

    /** Значения тестов. */
    private companion object {
        const val HOUR = 3_600L
        const val DAY = 86_400
    }
}
