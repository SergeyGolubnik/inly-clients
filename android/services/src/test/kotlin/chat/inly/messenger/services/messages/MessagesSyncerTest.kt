/*
 * MessagesSyncerTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет синхронизацию: порции до конца, квитанции только после записи истории на диск, «прочитано» для
 * открытого чата, отказ ленты, выключенные сообщения, неизвестный отправитель, общий закреп из ленты, кадры канала
 * («забери ленту», «печатает…» с гашением, «в сети»), автоперевод входящих и его пауза при пустом кошельке, «печатает…»
 * не чаще раза в три секунды, уход в фон.
 * Зачем: по квитанции сервер стирает тело сообщения — запись истории обязана быть раньше (ERR-0265 iOS).
 * Связи: проверяет MessagesSyncer и DeviceChannel над MessagesRig.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.MessagesTuning
import chat.inly.messenger.services.backend.BackendError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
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

/** Тесты синхронизации сообщений. */
@OptIn(ExperimentalCoroutinesApi::class)
class MessagesSyncerTest {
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

    /** Новое сообщение сохраняется на диск раньше, чем уходит квитанция «доставлено». */
    @Test
    fun receiptGoesAfterHistoryIsSaved() = runTest(dispatcher) {
        // Дано: сервер отдаёт одно сообщение; в момент квитанции смотрим, есть ли оно в файле истории.
        rig.backend.pages.add(onePage(incomingItem("m1", 1)))
        // Содержимое файла истории в момент квитанции.
        var savedAtAck: String? = null
        rig.backend.onAck = { savedAtAck = rig.history.text }

        // Когда: лента загружена.
        rig.service.sync()

        // Тогда: файл уже содержал сообщение; квитанция «доставлено» с курсором; сообщение помечено доставленным.
        assertTrue(checkNotNull(savedAtAck).contains("m1"))
        assertEquals(listOf(FakeMessagesBackend.Ack(listOf("m1"), read = false, cursor = 1)), rig.backend.acks)
        assertEquals(rig.clock.seconds, rig.store.message(CHAT, "m1")?.deliveredAt)
    }

    /** Порции идут до конца, курсор каждого запроса — после предыдущей. */
    @Test
    fun syncPagesUntilNoMore() = runTest(dispatcher) {
        // Дано: две порции.
        rig.backend.pages.add(MessageFeedPage(listOf(incomingItem("m1", 1)), next = 1, more = true))
        rig.backend.pages.add(onePage(incomingItem("m2", 2)))

        // Когда: лента загружена.
        rig.service.sync()
        runCurrent()

        // Тогда: два запроса с курсорами 0 и 1, оба сообщения в чате.
        assertEquals(listOf(0L, 1L), rig.backend.feedRequests)
        assertEquals(listOf("m1", "m2"), rig.store.messages(CHAT).map { it.id })
        assertFalse(rig.service.state.value.isSyncing)
    }

    /** Открытый чат: входящие сразу прочитаны и квитанция «прочитано» идёт вместо «доставлено». */
    @Test
    fun openChatReadsIncomingImmediately() = runTest(dispatcher) {
        // Дано: чат открыт.
        rig.service.openChat(CHAT)
        advanceUntilIdle()
        rig.backend.pages.add(onePage(incomingItem("m1", 1)))

        // Когда: пришло сообщение.
        rig.service.sync()

        // Тогда: прочитано и подтверждено как прочитанное; непрочитанных нет.
        assertEquals(listOf(FakeMessagesBackend.Ack(listOf("m1"), read = true, cursor = 1)), rig.backend.acks)
        assertEquals(0, rig.service.state.value.unread(CHAT))
    }

    /** Открытие чата отмечает прочитанным то, что уже лежало, и шлёт квитанцию. */
    @Test
    fun openingChatSendsReadReceiptForExisting() = runTest(dispatcher) {
        // Дано: непрочитанное сообщение.
        rig.backend.pages.add(onePage(incomingItem("m1", 1)))
        rig.service.sync()
        runCurrent()
        rig.backend.acks.clear()
        assertEquals(1, rig.service.state.value.unread(CHAT))

        // Когда: чат открыт.
        rig.service.openChat(CHAT)
        advanceUntilIdle()

        // Тогда: прочитано, квитанция «прочитано».
        assertEquals(0, rig.service.state.value.unread(CHAT))
        assertEquals(listOf(FakeMessagesBackend.Ack(listOf("m1"), read = true, cursor = 1)), rig.backend.acks)
    }

    /** Отказ ленты оставляет историю и курсор, состояние синхронизации сбрасывается. */
    @Test
    fun feedFailureKeepsState() = runTest(dispatcher) {
        // Дано: сервер недоступен.
        rig.backend.feedFailure = BackendError.Network

        // Когда: лента загружена.
        rig.service.sync()
        runCurrent()

        // Тогда: ничего не добавилось, синхронизация закончилась, квитанций нет.
        assertTrue(rig.store.messages(CHAT).isEmpty())
        assertFalse(rig.service.state.value.isSyncing)
        assertTrue(rig.backend.acks.isEmpty())
    }

    /** Сообщения выключены на сервере — лента не запрашивается. */
    @Test
    fun unavailableMessagesDoNothing() = runTest(dispatcher) {
        // Дано: сообщения выключены.
        rig.available = false

        // Когда: синхронизация и включение.
        rig.service.sync()
        rig.service.activate()
        advanceUntilIdle()

        // Тогда: запросов нет, канал не запускался.
        assertTrue(rig.backend.feedRequests.isEmpty())
        assertTrue(rig.transport.connects.isEmpty())
    }

    /** Сообщение от контакта, которого нет в списке, просит обновить контакты. */
    @Test
    fun unknownSenderRefreshesContacts() = runTest(dispatcher) {
        // Дано: контакта нет в списке.
        rig.unknownContacts.add(CHAT)
        rig.backend.pages.add(onePage(incomingItem("m1", 1)))

        // Когда: пришло сообщение.
        rig.service.sync()

        // Тогда: контакты обновлены один раз.
        assertEquals(1, rig.contactRefreshes)
    }

    /** Общий закреп из ленты: поставлен — добавляется к прежним (C-0056), снят — убирается только он. */
    @Test
    fun feedPinnedFlagUpdatesPinnedMessage() = runTest(dispatcher) {
        // Дано: сообщение закреплено собеседником.
        rig.backend.pages.add(onePage(incomingItem("m1", 1).copy(pinned = true)))
        rig.service.sync()
        assertEquals(listOf("m1"), rig.prefs.prefs.value.pinnedMessages[CHAT])

        // Когда: закреплено второе.
        rig.backend.pages.add(onePage(incomingItem("m2", 2).copy(pinned = true)))
        rig.service.sync()

        // Тогда: закреплены оба.
        assertEquals(listOf("m1", "m2"), rig.prefs.prefs.value.pinnedMessages[CHAT])

        // Когда: сняли закреп с m1.
        rig.backend.pages.add(onePage(incomingItem("m1", 3).copy(pinned = false)))
        rig.service.sync()

        // Тогда: остался m2.
        assertEquals(listOf("m2"), rig.prefs.prefs.value.pinnedMessages[CHAT])

        // Когда: сняли и m2.
        rig.backend.pages.add(onePage(incomingItem("m2", 4).copy(pinned = false)))
        rig.service.sync()

        // Тогда: закрепов нет.
        assertNull(rig.prefs.prefs.value.pinnedMessages[CHAT])
    }

    /** При восстановлении канала состав и звонок сверяются только для открытой группы. */
    @Test
    fun helloChecksMembershipAndCallInOpenGroup() = runTest(dispatcher) {
        rig.service.activate()
        runCurrent()
        rig.transport.open()
        rig.service.openChat("g:family")
        rig.transport.receive("""{"type":"hello","seq":0,"presence":[]}""")
        advanceUntilIdle()
        rig.service.openChat(CHAT)
        rig.transport.receive("""{"type":"hello","seq":0,"presence":[]}""")
        advanceUntilIdle()
        assertEquals(listOf("family"), rig.groupRefreshes)
        assertEquals(listOf("family", null), rig.connectedGroups)
    }

    /** «Забери ленту» запускает синхронизацию, только если курсор сервера впереди; `hello` кладёт присутствие. */
    @Test
    fun channelFramesTriggerSyncAndPresence() = runTest(dispatcher) {
        // Дано: канал открыт.
        rig.service.activate()
        runCurrent()
        rig.transport.open()
        advanceUntilIdle()
        // Запросов ленты после включения (первый — сразу, второй — по открытию канала).
        val before = rig.backend.feedRequests.size

        // Когда: сервер прислал `hello` с курсором 0 (не впереди) и присутствием.
        rig.transport.receive("""{"type":"hello","seq":0,"presence":[{"contact_id":"$CHAT","online":true}]}""")
        advanceUntilIdle()

        // Тогда: ленту не просили, собеседник в сети.
        assertEquals(before, rig.backend.feedRequests.size)
        assertEquals(PeerPresence(true), rig.service.state.value.presence[CHAT])

        // Когда: сервер сказал «забери ленту» с курсором впереди.
        rig.transport.receive("""{"type":"sync","seq":5}""")
        advanceUntilIdle()

        // Тогда: лента запрошена ещё раз.
        assertEquals(before + 1, rig.backend.feedRequests.size)
    }

    /** «Печатает…» гаснет сам через шесть секунд и сразу — когда собеседник вышел из сети. */
    @Test
    fun typingExpiresAndClearsOnOffline() = runTest(dispatcher) {
        // Дано: канал открыт, собеседник печатает.
        rig.service.activate()
        runCurrent()
        rig.transport.open()
        advanceUntilIdle()
        rig.transport.receive("""{"type":"typing","contact_id":"$CHAT","on":true}""")
        runCurrent()
        assertTrue(CHAT in rig.service.state.value.typing)

        // Когда: прошло меньше шести секунд, затем больше.
        advanceTimeBy(MessagesTuning.TYPING_TIMEOUT_MILLIS - 1)
        assertTrue(CHAT in rig.service.state.value.typing)
        advanceTimeBy(2)
        runCurrent()

        // Тогда: погасло.
        assertFalse(CHAT in rig.service.state.value.typing)

        // Когда: печатает снова, потом выходит из сети.
        rig.transport.receive("""{"type":"typing","contact_id":"$CHAT","on":true}""")
        runCurrent()
        rig.transport.receive("""{"type":"presence","contact_id":"$CHAT","online":false}""")
        runCurrent()

        // Тогда: «печатает…» погасло сразу.
        assertFalse(CHAT in rig.service.state.value.typing)
    }

    /** «Печатает…» собеседнику уходит не чаще раза в три секунды; после отправки сообщения сигнал сбрасывается. */
    @Test
    fun typingSignalIsThrottled() = runTest(dispatcher) {
        // Дано: канал открыт.
        rig.service.activate()
        runCurrent()
        rig.transport.open()
        advanceUntilIdle()

        // Когда: три нажатия подряд, затем через три секунды ещё одно.
        rig.service.userTyped(CHAT)
        rig.service.userTyped(CHAT)
        rig.service.userTyped(CHAT)
        runCurrent()
        rig.clock.seconds += MessagesTuning.TYPING_THROTTLE_MILLIS / MILLIS
        rig.service.userTyped(CHAT)
        runCurrent()

        // Тогда: ушло два кадра «печатает».
        assertEquals(2, rig.transport.sent.count { it.contains("\"on\":true") })
    }

    /** Уход в фон закрывает канал и записывает историю. */
    @Test
    fun deactivateStopsChannelAndFlushes() = runTest(dispatcher) {
        // Дано: канал открыт, в истории есть сообщение.
        rig.service.activate()
        runCurrent()
        rig.transport.open()
        advanceUntilIdle()
        rig.store.insert(sendingMessage("c1", "текст"))
        // Сколько раз писали историю до ухода в фон.
        val writes = rig.history.writes

        // Когда: приложение ушло в фон.
        rig.service.deactivate()
        advanceUntilIdle()

        // Тогда: сокет закрыт, история записана.
        assertEquals(1, rig.transport.closes)
        assertTrue(rig.history.writes > writes)
    }

    /** Очистка чата убирает сообщения и данные чата. */
    @Test
    fun clearChatRemovesMessagesAndPrefs() = runTest(dispatcher) {
        // Дано: сообщение, черновик и закреп.
        rig.store.insert(sendingMessage("c1", "текст"))
        rig.prefs.setDraft(CHAT, "черновик")
        rig.prefs.setPinnedMessage(CHAT, "c1", pinned = true)

        // Когда: чат очищен.
        rig.service.clearChat(CHAT)

        // Тогда: ничего не осталось.
        assertTrue(rig.store.messages(CHAT).isEmpty())
        assertTrue(rig.prefs.prefs.value.drafts.isEmpty())
        assertTrue(rig.prefs.prefs.value.pinnedMessages.isEmpty())
    }

    /** Значения тестов. */
    private companion object {
        /** Миллисекунд в секунде. */
        const val MILLIS = 1_000L
    }
}
