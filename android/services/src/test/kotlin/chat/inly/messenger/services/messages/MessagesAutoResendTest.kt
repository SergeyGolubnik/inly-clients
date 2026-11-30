/*
 * MessagesAutoResendTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет автоотправку после возвращения сети (C-0033, F04 С3): очередь «не отправлено» уходит сама
 * по порядку написания, по одному, тем же `client_id`; новая ошибка сети останавливает очередь; отказ не из-за сети
 * сам не повторяется; отправленное и чужое не трогаются; двойной проход не шлёт дублей.
 * Зачем: пользователь после метро не жмёт «Повторить», но сообщения не должны задваиваться и переставляться —
 * ошибка здесь стоит собеседнику лишнего текста, а отправителю потерянного сообщения.
 * Связи: проверяет MessageSenderImpl.resendPending и вызов по `onOpen` в BackendMessagesService.of над MessagesRig;
 * аналог на iOS — MessagesDurabilityTests (test_С3_…).
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Тесты автоотправки «не отправлено» после возвращения сети. */
@OptIn(ExperimentalCoroutinesApi::class)
class MessagesAutoResendTest {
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

    /** С3 (F04): три сообщения в двух чатах без сети ждут «не отправлено» и уходят сами по порядку написания. */
    @Test
    fun `С3 автоотправка уходит сама по порядку написания`() = runTest(dispatcher) {
        // Дано: сети нет, три сообщения в двух чатах.
        rig.backend.sendFailure = BackendError.Network
        rig.service.send("первое", CHAT)
        rig.clock.seconds += 1
        rig.service.send("второе", OTHER_CHAT)
        rig.clock.seconds += 1
        rig.service.send("третье", CHAT)
        // Очередь в порядке написания и ключи, с которыми она ждёт.
        val queue = (rig.store.messages(CHAT) + rig.store.messages(OTHER_CHAT)).sortedBy(ChatMessage::createdAt)
        val keys = queue.map { it.clientId }
        assertEquals(listOf("первое", "второе", "третье"), queue.map { it.text })
        assertTrue(queue.all { it.delivery == MessageDelivery.FAILED && it.failureCode == "network" })
        // Сколько попыток ушло без сети.
        val attempts = rig.backend.sent.size

        // Когда: сеть вернулась и очередь пошла сама.
        rig.backend.sendFailure = null
        rig.sender.resendPending()

        // Тогда: ушли все три по порядку написания, ключи прежние, «не отправлено» не осталось.
        assertEquals(listOf("первое", "второе", "третье"), rig.backend.sent.drop(attempts).map { it.text })
        assertEquals(keys, rig.backend.sent.drop(attempts).map { it.clientId })
        assertTrue(
            (rig.store.messages(CHAT) + rig.store.messages(OTHER_CHAT)).all { it.delivery == MessageDelivery.SENT },
        )
    }

    /** С3 (F04): очередь уходит сама по открытию канала — без «Повторить» и без ручного вызова. */
    @Test
    fun `С3 открытие канала отправляет очередь само`() = runTest(dispatcher) {
        // Дано: сети нет, два сообщения ждут в ленте «не отправлено».
        rig.backend.sendFailure = BackendError.Network
        rig.service.send("первое", CHAT)
        rig.clock.seconds += 1
        rig.service.send("второе", CHAT)
        // Сколько попыток ушло без сети.
        val attempts = rig.backend.sent.size

        // Когда: сеть вернулась, канал открылся сам (лента, затем очередь).
        rig.backend.sendFailure = null
        rig.channel.start()
        runCurrent()
        rig.transport.open()
        advanceUntilIdle()

        // Тогда: оба сообщения ушли по порядку и стали «отправлено».
        assertEquals(listOf("первое", "второе"), rig.backend.sent.drop(attempts).map { it.text })
        assertEquals(2, rig.store.messages(CHAT).size)
        assertTrue(rig.store.messages(CHAT).all { it.delivery == MessageDelivery.SENT })
    }

    /** С3 (F04): сеть пропала снова на втором сообщении — первое ушло, остальные ждут, третье не отправлялось. */
    @Test
    fun `С3 новая ошибка сети останавливает очередь`() = runTest(dispatcher) {
        // Дано: три сообщения не ушли из-за сети.
        rig.backend.sendFailure = BackendError.Network
        rig.service.send("первое", CHAT)
        rig.clock.seconds += 1
        rig.service.send("второе", CHAT)
        rig.clock.seconds += 1
        rig.service.send("третье", CHAT)
        // Сколько попыток ушло без сети.
        val attempts = rig.backend.sent.size

        // Когда: сеть вернулась только на первое — на втором пропала снова.
        rig.backend.sendFailure = null
        rig.backend.sendResult = { message ->
            if (rig.backend.sent.size == attempts + 1) rig.backend.sendFailure = BackendError.Network
            SentMessage("server-${message.clientId}", seq = 1, targetLanguage = "en")
        }
        rig.sender.resendPending()

        // Тогда: ушло первое, второе снова «не отправлено», третье даже не пробовали.
        assertEquals(listOf("первое", "второе"), rig.backend.sent.drop(attempts).map { it.text })
        // Сообщения ленты по тексту.
        val messages = rig.store.messages(CHAT).associateBy { it.text }
        assertEquals(MessageDelivery.SENT, messages["первое"]?.delivery)
        assertEquals(MessageDelivery.FAILED, messages["второе"]?.delivery)
        assertEquals("network", messages["второе"]?.failureCode)
        assertEquals(MessageDelivery.FAILED, messages["третье"]?.delivery)
    }

    /** С3 (F04): отказ не из-за сети (блок) сам не повторяется — ждёт «Повторить». */
    @Test
    fun `С3 отказ не из-за сети сам не повторяется`() = runTest(dispatcher) {
        // Дано: сервер отказал по делу — собеседник заблокирован.
        rig.backend.sendFailure = BackendError.Http(409, BackendErrorCode.PEER_BLOCKED, "blocked", null)
        rig.service.send("блок", CHAT)
        // Сколько попыток было с отказом.
        val attempts = rig.backend.sent.size
        assertEquals("peer_blocked", rig.store.messages(CHAT).single().failureCode)

        // Когда: сеть вернулась и очередь автоотправки прошла.
        rig.backend.sendFailure = null
        rig.sender.resendPending()

        // Тогда: сама не повторилась, сообщение осталось «не отправлено».
        assertEquals(attempts, rig.backend.sent.size)
        assertEquals(MessageDelivery.FAILED, rig.store.messages(CHAT).single().delivery)
    }

    /** С3 (F04): отправленное и чужое не трогаются, двойной проход подряд не шлёт дублей. */
    @Test
    fun `С3 отправленное и чужое не трогаются двойным проходом`() = runTest(dispatcher) {
        // Дано: одно сообщение уже отправлено, в чате лежит чужое, третье «не отправлено» из-за сети.
        rig.service.send("отправленное", CHAT)
        rig.clock.seconds += 1
        rig.store.insert(
            ChatMessage(
                id = "peer-1",
                clientId = null,
                contactId = CHAT,
                outgoing = false,
                text = "чужое",
                createdAt = rig.clock.seconds,
                delivery = MessageDelivery.SENT,
            ),
        )
        rig.clock.seconds += 1
        rig.backend.sendFailure = BackendError.Network
        rig.service.send("не отправлено", CHAT)
        // Сколько попыток ушло без сети.
        val attempts = rig.backend.sent.size

        // Когда: сеть вернулась и проход очереди случился дважды подряд.
        rig.backend.sendFailure = null
        rig.sender.resendPending()
        rig.sender.resendPending()

        // Тогда: ушло только «не отправлено» и ровно один раз.
        assertEquals(listOf("не отправлено"), rig.backend.sent.drop(attempts).map { it.text })
        assertEquals(3, rig.store.messages(CHAT).size)
    }

    /** Значения тестов. */
    private companion object {
        /** Контакт второго чата. */
        const val OTHER_CHAT = "chat-2"
    }
}
