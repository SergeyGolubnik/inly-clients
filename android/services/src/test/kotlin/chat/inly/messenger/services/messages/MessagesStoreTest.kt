/*
 * MessagesStoreTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет историю чатов: слияние ленты и курсор, новые чужие сообщения без дублей, прочитанные,
 * сохранение и чтение файла, порча файла, предел сообщений в чате и удаление файлов вместе с сообщениями.
 * Зачем: сервер стирает тело после квитанции, значит, потеря истории — потеря сообщений (ERR-0265 iOS).
 * Связи: проверяет MessagesStore и MessagesStoreOps с файлами в памяти.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.MessagesTuning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Тесты истории сообщений. */
@OptIn(ExperimentalCoroutinesApi::class)
class MessagesStoreTest {
    /** Временная папка для файлов вложений. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Диспетчер теста. */
    private val dispatcher = StandardTestDispatcher()

    /** Область приложения на диспетчере теста. */
    private val appScope = CoroutineScope(dispatcher + SupervisorJob())

    /** Файл истории в памяти. */
    private val history = MemoryHistoryFile()

    /** Останавливает область теста. */
    @After
    fun tearDown() {
        appScope.cancel()
    }

    /** Новые чужие сообщения возвращаются один раз, повтор записи их не дублирует, курсор растёт. */
    @Test
    fun applyReturnsFreshOnceAndAdvancesCursor() = runTest(dispatcher) {
        // Дано: пустая история.
        val store = store()

        // Когда: пришли два сообщения, затем то же ещё раз.
        val first = store.apply(listOf(incomingItem("m1", 1), incomingItem("m2", 2)), next = 2)
        val again = store.apply(listOf(incomingItem("m2", 3).copy(deliveredAt = 5)), next = 3)

        // Тогда: первый раз — оба, второй — никого, в чате два сообщения, курсор 3.
        assertEquals(listOf("m1", "m2"), first.map { it.id })
        assertTrue(again.isEmpty())
        assertEquals(2, store.messages(CHAT).size)
        assertEquals(3L, store.cursor)
    }

    /** Курсор не откатывается, если порция пришла со старым значением. */
    @Test
    fun cursorNeverGoesBack() = runTest(dispatcher) {
        // Дано: история с курсором 10.
        val store = store()
        store.apply(listOf(incomingItem("m1", 10)), next = 10)

        // Когда: порция с меньшим курсором.
        store.apply(emptyList(), next = 4)

        // Тогда: курсор 10.
        assertEquals(10L, store.cursor)
    }

    /** Своё сообщение находится по `client_id`, получает id сервера и остаётся одним. */
    @Test
    fun outgoingMatchesByClientId() = runTest(dispatcher) {
        // Дано: отправляемое сообщение.
        val store = store()
        store.insert(sendingMessage("client-1", "Привет"))

        // Когда: лента вернула его с id сервера.
        val fresh = store.apply(listOf(outgoingItem("server-1", "client-1", seq = 4)), next = 4)

        // Тогда: оно одно, под id сервера, и не считается новым чужим.
        assertTrue(fresh.isEmpty())
        assertEquals(listOf("server-1"), store.messages(CHAT).map { it.id })
        assertNotNull(store.message(CHAT, "client-1"))
    }

    /**
     * Своё сообщение с другого моего устройства (C-0042): приходит с телом, попадает в копии,
     * не в новые чужие; без тела — не показывается.
     */
    @Test
    fun ownCopyFromOtherDeviceComesWithBody() = runTest(dispatcher) {
        // Дано: пустая история.
        val store = store()
        val copies = mutableListOf<chat.inly.messenger.models.messages.ChatMessage>()

        // Когда: лента вернула своё с телефона с телом и своё без тела.
        val fresh = store.apply(
            listOf(outgoingItem("s1", "c1", seq = 1).copy(text = "с телефона"), outgoingItem("s2", "c2", seq = 2)),
            next = 2,
            copies = copies,
        )

        // Тогда: в чате одно своё с текстом, оно в копиях, новых чужих нет.
        assertTrue(fresh.isEmpty())
        assertEquals(listOf("с телефона"), store.messages(CHAT).map { it.text })
        assertTrue(store.messages(CHAT).single().outgoing)
        assertEquals(listOf("s1"), copies.map { it.id })
    }

    /** Перенесённая история добавляет только то, чего нет: пришедшее лентой не перезаписывается (C-0042). */
    @Test
    fun importHistoryKeepsWhatIsThere() = runTest(dispatcher) {
        // Дано: в чате уже есть m2 из ленты.
        val store = store()
        store.apply(listOf(incomingItem("m2", 2, text = "из ленты")), next = 2)

        // Когда: пришёл пакет с m1 и m2.
        store.importHistory(
            mapOf(
                CHAT to listOf(
                    incomingMessage("m1", "старое", createdAt = 1),
                    incomingMessage("m2", "из пакета", createdAt = 2),
                ),
            ),
        )

        // Тогда: два сообщения по порядку, m2 — из ленты, курсор прежний.
        assertEquals(listOf("старое", "из ленты"), store.messages(CHAT).map { it.text })
        assertEquals(2L, store.cursor)
    }

    /** Лента нового телефона пришла раньше пакета — без конверта, без текста: пакет дополняет тело (C-0066, С5 F24). */
    @Test
    fun importHistoryFillsBodyOfFeedMessageWithoutText() = runTest(dispatcher) {
        // Дано: m1 пришло лентой без текста (конверт был только у старого телефона).
        val store = store()
        store.apply(listOf(incomingItem("m1", 1, text = null)), next = 1)

        // Когда: пришёл пакет с текстом m1.
        store.importHistory(mapOf(CHAT to listOf(incomingMessage("m1", "из пакета", createdAt = 1))))

        // Тогда: одно сообщение, текст из пакета, курсор прежний.
        assertEquals(listOf("из пакета"), store.messages(CHAT).map { it.text })
        assertEquals(1L, store.cursor)
    }

    /** История сохраняется и читается заново, а отправка, прерванная перезапуском, становится «не отправлено». */
    @Test
    fun savedHistoryRoundTripsAndMarksInterruptedSendAsFailed() = runTest(dispatcher) {
        // Дано: история с принятым чужим и отправляемым своим.
        val store = store()
        store.apply(listOf(incomingItem("m1", 1)), next = 1)
        store.insert(sendingMessage("client-1", "ещё не ушло", createdAt = 50))
        store.flush()

        // Когда: история открыта заново из того же файла.
        val reopened = store()

        // Тогда: курсор, чужое сообщение и «не отправлено» с кодом сети (повтор тем же client_id).
        assertEquals(1L, reopened.cursor)
        assertEquals(listOf("m1", "client-1"), reopened.messages(CHAT).map { it.id })
        // Прерванная отправка после перезапуска.
        val interrupted = checkNotNull(reopened.message(CHAT, "client-1"))
        assertEquals("network", interrupted.failureCode)
        assertEquals("ещё не ушло", interrupted.text)
    }

    /** Несколько изменений подряд дают одну запись через задержку. */
    @Test
    fun changesAreSavedOnceAfterDelay() = runTest(dispatcher) {
        // Дано: история и записей ещё не было.
        val store = store()
        history.text = null

        // Когда: три изменения подряд.
        store.insert(sendingMessage("c1", "a"))
        store.insert(sendingMessage("c2", "b"))
        store.insert(sendingMessage("c3", "c"))
        advanceTimeBy(MessagesTuning.SAVE_DELAY_MILLIS + 1)
        dispatcher.scheduler.runCurrent()

        // Тогда: файл записан один раз.
        assertEquals(1, history.writes)
    }

    /** Нечитаемый файл откладывается в сторону, история начинается пустой. */
    @Test
    fun unreadableFileIsSetAside() = runTest(dispatcher) {
        // Дано: файл с мусором.
        history.text = "{это не история"

        // Когда: открыта история.
        val store = store()

        // Тогда: файл отложен, чатов нет.
        assertTrue(history.setAside)
        assertTrue(store.chats.value.isEmpty())
    }

    /** Сверх предела старые сообщения уходят вместе с файлами вложений. */
    @Test
    fun overflowDropsOldestMessagesAndTheirFiles() = runTest(dispatcher) {
        // Дано: чат на пределе, у самого старого — файл вложения.
        val files = MemoryAttachmentFiles(folder.root)
        val store = store(files)
        val oldFile = files.write(byteArrayOf(1, 2, 3), "jpg")
        store.insert(sendingMessage("old", "фото", createdAt = 1).copy(attachment = photo().copy(localFile = oldFile)))
        repeat(MessagesTuning.MAX_MESSAGES_PER_CHAT - 1) { index ->
            store.insert(sendingMessage("m$index", "x", createdAt = 2L + index))
        }
        assertEquals(MessagesTuning.MAX_MESSAGES_PER_CHAT, store.messages(CHAT).size)

        // Когда: добавлено ещё одно сообщение.
        store.insert(sendingMessage("newest", "последнее", createdAt = Long.MAX_VALUE))

        // Тогда: самого старого нет, файл удалён, предел соблюдён.
        assertEquals(MessagesTuning.MAX_MESSAGES_PER_CHAT, store.messages(CHAT).size)
        assertFalse(store.messages(CHAT).any { it.id == "old" })
        assertFalse(files.stored.containsKey(oldFile))
    }

    /** Прочитанные: возвращаются id непрочитанных чужих, второй раз — пусто; непрочитанные считаются. */
    @Test
    fun markReadReturnsIdsOnce() = runTest(dispatcher) {
        // Дано: два чужих непрочитанных и одно своё.
        val store = store()
        store.apply(listOf(incomingItem("m1", 1), incomingItem("m2", 2)), next = 2)
        store.insert(sendingMessage("c1", "своё"))
        assertEquals(2, store.unreadCount(CHAT))

        // Когда: чат прочитан.
        val first = store.markRead(CHAT, at = 77)
        val second = store.markRead(CHAT, at = 78)

        // Тогда: два id, затем пусто; непрочитанных нет; время прочтения первое.
        assertEquals(listOf("m1", "m2"), first)
        assertTrue(second.isEmpty())
        assertEquals(0, store.unreadCount(CHAT))
        assertEquals(77L, store.message(CHAT, "m1")?.readAt)
    }

    /** Удаление у себя и очистка чата убирают файлы; «Очистить» хранилища оставляет пузыри без файлов. */
    @Test
    fun removalsDeleteFiles() = runTest(dispatcher) {
        // Дано: два сообщения с файлами.
        val files = MemoryAttachmentFiles(folder.root)
        val store = store(files)
        val a = files.write(byteArrayOf(1), "jpg")
        val b = files.write(byteArrayOf(2), "jpg")
        store.insert(sendingMessage("a", "1").copy(attachment = photo().copy(localFile = a)))
        store.insert(sendingMessage("b", "2", createdAt = 2).copy(attachment = photo().copy(localFile = b)))

        // Когда: одно удалено у себя.
        store.remove(CHAT, "a")

        // Тогда: файла a нет, b на месте.
        assertFalse(files.stored.containsKey(a))
        assertTrue(files.stored.containsKey(b))

        // Когда: хранилище очищено.
        store.forgetLocalFiles()

        // Тогда: сообщение осталось, файла у него нет.
        assertTrue(files.stored.isEmpty())
        assertEquals(null, store.message(CHAT, "b")?.attachment?.localFile)

        // Когда: чат очищен.
        store.clear(CHAT)

        // Тогда: чата нет.
        assertTrue(store.messages(CHAT).isEmpty())
    }

    /** Чаты удалённых контактов уходят, чаты оставшихся — нет. */
    @Test
    fun pruneKeepsOnlyKnownContacts() = runTest(dispatcher) {
        // Дано: два чата.
        val store = store()
        store.insert(sendingMessage("a", "в первом"))
        store.insert(sendingMessage("b", "во втором").copy(contactId = "chat-2"))

        // Когда: оставлен только второй контакт.
        store.prune(setOf("chat-2"))

        // Тогда: первого чата нет.
        assertEquals(setOf("chat-2"), store.chats.value.keys)
    }

    /** История над общим хранилищем [history] и [files]; запись идёт без очереди тестового диспетчера. */
    private fun TestScope.store(files: AttachmentFiles? = null): MessagesStore =
        MessagesStore(history, files, appScope, io = Dispatchers.Unconfined)
}

/** Чужое сообщение в истории (пакет переноса). */
private fun incomingMessage(id: String, text: String, createdAt: Long) =
    chat.inly.messenger.models.messages.ChatMessage(
        id = id,
        clientId = null,
        contactId = CHAT,
        outgoing = false,
        text = text,
        createdAt = createdAt
    )
