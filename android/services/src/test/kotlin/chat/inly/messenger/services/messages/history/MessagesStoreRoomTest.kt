/*
 * MessagesStoreRoomTest.kt
 * Inly Android · Services · Тесты · Хранилище истории
 *
 * Что делает: проверяет связку истории с Room: MessagesStore читает прежний JSON через RoomHistoryStorage, пишет
 * снимок в базу и после перезапуска видит и перенесённые, и новые сообщения.
 * Зачем: отдельные тесты хранилища и истории по отдельности зелёные, но потеряться может сама связка — загрузка в
 * `init`, отложенная запись и сравнение списков чатов по ссылке (ADR-045).
 * Связи: проверяет MessagesStore и RoomHistoryStorage вместе; фикстура — resources/history-legacy.json.
 */

package chat.inly.messenger.services.messages.history

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.messages.FileHistoryFile
import chat.inly.messenger.services.messages.MessagesStore
import chat.inly.messenger.services.messages.insert
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Тесты связки истории с Room. */
@RunWith(RobolectricTestRunner::class)
class MessagesStoreRoomTest {
    /** Временная папка: прежний JSON и его копии. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Поток базы: в главный поток Room запросы не пускает. */
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()

    /** Диспетчер ввода-вывода истории — отдельный поток, как в приложении. */
    private val io = worker.asCoroutineDispatcher()

    /** Область приложения: в ней идёт отложенная запись. */
    private val scope = CoroutineScope(io + SupervisorJob())

    /** Часы: время в имени переименованного файла. */
    private val clock = 1_700_000_000L

    /** База истории в памяти. */
    private lateinit var database: HistoryDatabase

    /** Папка прежнего файла истории. */
    private lateinit var historyFolder: File

    /** Открывает пустую базу и папку прежнего файла. */
    @Before
    fun open() {
        // База в памяти: та же схема, что в бою, но без файла.
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            HistoryDatabase::class.java,
        ).build()
        // Папка прежней истории: как `files/messages` в приложении.
        historyFolder = folder.newFolder("messages")
    }

    /** Останавливает область, поток и базу. */
    @After
    fun close() {
        scope.cancel()
        io.close()
        database.close()
    }

    /** Прежний JSON переносится, новое сообщение дописывается и переживает перезапуск. */
    @Test
    fun storeMigratesLegacyJsonAndKeepsNewMessages() {
        // Дано: прежний файл истории из фикстуры.
        File(historyFolder, "history.json").writeText(fixture())

        // Когда: история открыта первый раз.
        val first = store()

        // Тогда: прежние сообщения и курсор на месте, файл переименован.
        assertEquals(42L, first.cursor)
        assertEquals(2, first.messages("c-anna").size)
        assertTrue(File(historyFolder, "history-migrated-$clock.json").exists())

        // Когда: пришло своё новое сообщение и история записана перед квитанцией.
        first.insert(
            ChatMessage(
                id = "new-1",
                clientId = "new-1",
                contactId = "c-anna",
                outgoing = true,
                text = "новое",
                createdAt = 1_700_000_100,
            ),
        )
        runBlocking(io) { first.flush() }

        // Тогда: после перезапуска видны и перенесённые, и новое сообщение, последним.
        val reopened = store()
        assertEquals(3, reopened.messages("c-anna").size)
        assertEquals("new-1", reopened.messages("c-anna").last().id)
        assertEquals("новое", reopened.messages("c-anna").last().text)
        assertEquals(2, reopened.messages("c-boris").size)
    }

    /** История над базой и прежним файлом в папке теста. */
    private fun store(): MessagesStore {
        // Прежний файл истории: тот же путь, что в бою.
        val legacy = FileHistoryFile(File(historyFolder, "history.json"), { clock })
        return MessagesStore(RoomHistoryStorage(database, legacy, { clock }), null, scope, io)
    }

    /** Содержимое фикстуры прежней истории. */
    private fun fixture(): String =
        requireNotNull(javaClass.getResourceAsStream("/history-legacy.json")) { "нет фикстуры history-legacy.json" }
            .bufferedReader().use { reader -> reader.readText() }
}
