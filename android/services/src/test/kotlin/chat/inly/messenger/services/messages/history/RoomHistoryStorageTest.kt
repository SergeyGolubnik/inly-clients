/*
 * RoomHistoryStorageTest.kt
 * Inly Android · Services · Тесты · Хранилище истории
 *
 * Что делает: проверяет переезд истории из прежнего JSON в Room и запись снимка в базу: все поля и вложения, повторное
 * открытие без дублей, битый и отсутствующий JSON, обрыв транзакции переезда, изменения и удаления при записи,
 * пустой снимок («Удалить мои данные») и порядок сообщений по `created_at`.
 * Зачем: история — единственная копия сообщений на телефоне (сервер стирает тело после доставки, ADR-0027 iOS),
 * поэтому переезд обязан переносить всё поле в поле и повторяться после обрыва, а не терять чаты (ADR-045).
 * Связи: проверяет RoomHistoryStorage, HistoryDatabase, HistoryDao и MessageRow; фикстура —
 * resources/history-legacy.json; подменяет запросы FailingHistoryDao и RecordingHistoryDao.
 */

package chat.inly.messenger.services.messages.history

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.messages.FileHistoryFile
import chat.inly.messenger.services.messages.MessagesArchive
import chat.inly.messenger.services.messages.StoredAttachment
import chat.inly.messenger.services.messages.StoredMessage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

/** Тесты хранилища истории в Room. */
@RunWith(RobolectricTestRunner::class)
class RoomHistoryStorageTest {
    /** Временная папка: прежний JSON и его копии. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Поток базы: в главный поток Room запросы не пускает. */
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()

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

    /** Закрывает базу и поток. */
    @After
    fun close() {
        database.close()
        worker.shutdown()
    }

    /** Переезд переносит все поля, вложения и курсор, а прежний файл переименовывает. */
    @Test
    fun migrationKeepsEveryFieldAndRenamesJson() {
        // Дано: прежний файл истории, собранный из настоящего формата MessagesArchive.
        val json = fixture()
        val legacy = legacyJson(json)
        // Ожидаемое содержимое — тот же JSON, разобранный прежним кодом.
        val expected = BackendJson.format.decodeFromString(MessagesArchive.serializer(), json)

        // Когда: историю открыли впервые.
        val loaded = db { storage().load() }

        // Тогда: снимок совпадает поле в поле.
        assertEquals(expected, loaded)
        // Вложение первого сообщения перенесено целиком.
        val attachment = loaded?.chats?.get("c-anna")?.first()?.attachment
        assertEquals(
            StoredAttachment(
                kind = "image",
                mime = "image/jpeg",
                size = 204800,
                name = "photo.jpg",
                width = 1920,
                height = 1080,
                localFile = "att-1.jpg",
                translatedFile = "att-1.de.m4a",
                serverId = "srv-att-1",
                available = true,
            ),
            attachment,
        )
        // Прежний файл переименован в копию с временем переезда, содержимое копии не изменилось.
        val migrated = File(historyFolder, "history-migrated-$clock.json")
        assertFalse(legacy.exists())
        assertTrue(migrated.exists())
        assertEquals(json, migrated.readText())
    }

    /** Повторное открытие не переносит историю снова и не даёт дублей. */
    @Test
    fun secondLoadDoesNotImportAgain() {
        // Дано: история уже перенесена.
        val legacy = legacyJson(fixture())
        val first = db { storage().load() }
        // Подложенный по старому пути JSON: его не должно быть видно — флаг переезда уже стоит.
        legacy.writeText(
            """{"cursor":999,"chats":{"c-anna":[""" +
                """{"id":"new","contactId":"c-anna","outgoing":false,"createdAt":1}]}}""",
        )

        // Когда: история открыта заново, уже другим экземпляром хранилища на той же базе.
        val again = db { storage().load() }

        // Тогда: снимок тот же, сообщений ровно столько же, курсор прежний, новый JSON не тронут.
        assertEquals(first, again)
        assertEquals(4, again?.chats?.values?.sumOf { list -> list.size })
        assertEquals(42L, again?.cursor)
        assertTrue(legacy.exists())
    }

    /** Битый JSON откладывается рядом, база остаётся пустой, флаг переезда ставится. */
    @Test
    fun brokenJsonIsSetAsideAndBaseStaysEmpty() {
        // Дано: файл с мусором вместо истории.
        val legacy = legacyJson("{это не история")

        // Когда: историю открыли впервые.
        val loaded = db { storage().load() }

        // Тогда: история пустая, файл отложен как нечитаемый.
        assertEquals(MessagesArchive(), loaded)
        assertFalse(legacy.exists())
        assertTrue(File(historyFolder, "history-unreadable-$clock.json").exists())

        // Когда: по старому пути появился нормальный JSON.
        legacyJson(fixture())

        // Тогда: он уже не читается — переезд считается сделанным.
        assertEquals(MessagesArchive(), db { storage().load() })
        assertTrue(legacy.exists())
    }

    /** Без прежнего файла история пустая, а флаг ставится: позже появившийся JSON не переносится. */
    @Test
    fun missingJsonLeavesEmptyHistoryAndMarksImported() {
        // Когда: прежнего файла нет вовсе.
        val loaded = db { storage().load() }

        // Тогда: история пустая.
        assertEquals(MessagesArchive(), loaded)

        // Когда: JSON появился позже.
        val legacy = legacyJson(fixture())

        // Тогда: он не переносится, файл на месте.
        assertEquals(MessagesArchive(), db { storage().load() })
        assertTrue(legacy.exists())
    }

    /** Обрыв посреди переезда откатывает базу, не трогает JSON, а следующее открытие переносит историю. */
    @Test
    fun failedMigrationKeepsJsonAndRetriesOnNextLoad() {
        // Дано: прежний файл и база, у которой падает вставка сообщений.
        val json = fixture()
        val legacy = legacyJson(json)
        // Хранилище с подменой запросов: вставка обрывается.
        val failing = storage { db -> FailingHistoryDao(db.historyDao()) }

        // Когда: историю открыли впервые — транзакция переезда обрывается.
        val failed = db { failing.load() }

        // Тогда: снимка нет, база пуста, прежний файл на месте и не переименован.
        assertNull(failed)
        assertTrue(legacy.exists())
        assertFalse(File(historyFolder, "history-migrated-$clock.json").exists())
        assertTrue(db { database.historyDao().messages() }.isEmpty())

        // Когда: следующее открытие с исправной базой.
        val loaded = db { storage().load() }

        // Тогда: история перенесена целиком, файл переименован.
        val expected = BackendJson.format.decodeFromString(MessagesArchive.serializer(), json)
        assertEquals(expected, loaded)
        assertFalse(legacy.exists())
    }

    /** Запись снимка: изменение сообщения, удаление чата и курсор видны после нового открытия. */
    @Test
    fun saveWritesChangesDeletionsAndCursor() {
        // Дано: пустая база и снимок с двумя чатами.
        val storage = storage()
        db { storage.load() }
        // Сообщения первого чата, старые первыми.
        val anna = listOf(message("a-1", "c-anna", 1), message("a-2", "c-anna", 2))
        // Сообщение второго чата.
        val boris = listOf(message("b-1", "c-boris", 3))
        // Первый сохранённый снимок.
        val first = MessagesArchive(5, mapOf("c-anna" to anna, "c-boris" to boris))

        // Когда: снимок сохранён.
        db { storage.save(first) }

        // Тогда: он читается обратно как есть.
        assertEquals(first, db { storage().load() })

        // Когда: из первого чата ушло старое сообщение, второй чат исчез, курсор вырос.
        db { storage.save(MessagesArchive(9, mapOf("c-anna" to listOf(anna[1])))) }

        // Тогда: после нового открытия — один чат, одно сообщение, курсор 9.
        val loaded = db { storage().load() }
        assertEquals(9L, loaded?.cursor)
        assertEquals(setOf("c-anna"), loaded?.chats?.keys)
        assertEquals(listOf("a-2"), loaded?.chats?.get("c-anna")?.map { it.id })
    }

    /** При записи пишутся только изменившиеся чаты, а курсор — всегда. */
    @Test
    fun saveWritesOnlyChangedChats() {
        // Дано: хранилище со счётчиком вставок.
        val recording = RecordingHistoryDao(database.historyDao())
        // Хранилище с подменой запросов: вставки считаются.
        val storage = storage { recording }
        db { storage.load() }
        // Списки чатов: второй снимок повторяет их теми же объектами.
        val anna = listOf(message("a-1", "c-anna", 1))
        val boris = listOf(message("b-1", "c-boris", 2))

        // Когда: сохранён снимок с двумя чатами.
        db { storage.save(MessagesArchive(1, mapOf("c-anna" to anna, "c-boris" to boris))) }

        // Тогда: вставок столько же, сколько изменившихся чатов.
        assertEquals(2, recording.inserts)

        // Когда: сохранён тот же снимок, но с другим курсором.
        db { storage.save(MessagesArchive(2, mapOf("c-anna" to anna, "c-boris" to boris))) }

        // Тогда: чаты не перезаписывались, а курсор записан.
        assertEquals(2, recording.inserts)
        assertEquals("2", db { recording.meta("cursor") })
    }

    /** Пустой снимок («Удалить мои данные») очищает базу и курсор. */
    @Test
    fun emptySnapshotClearsBaseAndCursor() {
        // Дано: сохранённый чат.
        val storage = storage()
        db { storage.load() }
        db { storage.save(MessagesArchive(11, mapOf("c-anna" to listOf(message("a-1", "c-anna", 1))))) }

        // Когда: сохранён пустой снимок.
        db { storage.save(MessagesArchive()) }

        // Тогда: после нового открытия истории нет, курсор 0, строк в базе нет.
        assertEquals(MessagesArchive(), db { storage().load() })
        assertTrue(db { database.historyDao().messages() }.isEmpty())
    }

    /** Сбой базы на записи не роняет приложение: прежняя история и курсор остаются. */
    @Test
    fun failedSaveKeepsPreviousHistory() {
        // Дано: сохранённый чат.
        val storage = storage()
        db { storage.load() }
        // Сообщение чата.
        val anna = listOf(message("a-1", "c-anna", 1))
        db { storage.save(MessagesArchive(1, mapOf("c-anna" to anna))) }

        // Когда: сохраняет хранилище с падающей вставкой.
        val failing = storage { db -> FailingHistoryDao(db.historyDao()) }
        db { failing.load() }
        db { failing.save(MessagesArchive(2, mapOf("c-anna" to listOf(message("a-2", "c-anna", 2))))) }

        // Тогда: запись откатилась, прежние история и курсор на месте.
        val loaded = db { storage().load() }
        assertEquals(1L, loaded?.cursor)
        assertEquals(listOf("a-1"), loaded?.chats?.get("c-anna")?.map { it.id })
    }

    /** Порядок сообщений чата — по `created_at`, даже если снимок сохранялся вразнобой. */
    @Test
    fun loadKeepsCreatedAtOrder() {
        // Дано: снимок, в котором сообщения лежат не по времени.
        val storage = storage()
        db { storage.load() }
        // Сообщения чата вразнобой: позднее, раннее, среднее.
        val shuffled = listOf(
            message("late", "c-anna", 300),
            message("early", "c-anna", 100),
            message("middle", "c-anna", 200),
        )

        // Когда: снимок сохранён.
        db { storage.save(MessagesArchive(1, mapOf("c-anna" to shuffled))) }

        // Тогда: после открытия — по времени создания.
        val loaded = db { storage().load() }
        assertEquals(listOf("early", "middle", "late"), loaded?.chats?.get("c-anna")?.map { it.id })
    }

    /** Содержимое фикстуры прежней истории. */
    private fun fixture(): String =
        requireNotNull(javaClass.getResourceAsStream("/history-legacy.json")) { "нет фикстуры history-legacy.json" }
            .bufferedReader().use { reader -> reader.readText() }

    /** Кладёт [json] в прежний файл истории и отдаёт этот файл. */
    private fun legacyJson(json: String): File {
        // Файл прежней истории: путь как в приложении (`files/messages/history.json`).
        val file = File(historyFolder, "history.json")
        file.writeText(json)
        return file
    }

    /** Хранилище над базой; [dao] — подмена запросов, иначе обычные. */
    private fun storage(dao: ((HistoryDatabase) -> HistoryDao)? = null): RoomHistoryStorage {
        // Прежний файл истории: тот же путь, что в бою.
        val legacy = FileHistoryFile(File(historyFolder, "history.json"), { clock })
        return RoomHistoryStorage(database, legacy, { clock }, dao ?: { db -> db.historyDao() })
    }

    /** Сообщение чата [contactId] с id [id], созданное в [createdAt], без вложения. */
    private fun message(id: String, contactId: String, createdAt: Long): StoredMessage =
        StoredMessage(id = id, contactId = contactId, outgoing = false, text = "текст $id", createdAt = createdAt)

    /** Выполняет [block] на потоке базы: в главный поток Room запросы не пускает. */
    private fun <T> db(block: () -> T): T = worker.submit(block).get()
}
