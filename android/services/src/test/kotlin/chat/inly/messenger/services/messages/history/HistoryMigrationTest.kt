/*
 * HistoryMigrationTest.kt
 * Inly Android · Services · Тесты · Хранилище истории
 *
 * Что делает: открывает базы версий 11–15 с сообщением и проверяет переход на версию 16.
 * Зачем: переписка пользователя не должна пропасть при обновлении (C-0115, C-0121, C-0118).
 * Связи: проверяет HistoryDatabase; прежние схемы — schemas/…/11.json и 12.json.
 */

package chat.inly.messenger.services.messages.history

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Тест перехода базы на последнюю версию. */
@RunWith(RobolectricTestRunner::class)
class HistoryMigrationTest {
    /** Сообщение и быстрая фраза прежней версии остаются, карточек у них нет. */
    @Test
    fun version11KeepsMessages() = upgrade(from = 11) { row ->
        assertNull(row.cal)
    }

    /** Версия с календарём (C-0115): запись календаря переживает появление карточек. */
    @Test
    fun version12KeepsCalendar() = upgrade(from = 12, extra = mapOf("cal" to CALENDAR)) { row ->
        assertEquals(CALENDAR, row.cal)
    }

    /** Версия с карточками (C-0118): календарь цел, действий с альбомами ещё нет. */
    @Test
    fun version13KeepsCalendar() = upgrade(from = 13, extra = mapOf("cal" to CALENDAR)) { row ->
        assertEquals(CALENDAR, row.cal)
        assertNull(row.alb)
    }

    /** Версия с альбомами (C-0116): календарь цел, SOS ещё нет (C-0117). */
    @Test
    fun version14KeepsCalendar() = upgrade(from = 14, extra = mapOf("cal" to CALENDAR)) { row ->
        assertEquals(CALENDAR, row.cal)
    }

    /** Обновляет базу версии [from] до текущей и сверяет единственную строку. */
    private fun upgrade(from: Int, extra: Map<String, String> = emptyMap(), check: (MessageRow) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("migration$from.db").apply { parentFile?.mkdirs() }
        createVersion(from, file, extra)
        val database = Room.databaseBuilder(context, HistoryDatabase::class.java, file.path)
            .allowMainThreadQueries()
            .build()
        try {
            val row = database.historyDao().messages().single()
            assertEquals("Я дома", row.text)
            assertTrue(row.arrival)
            assertNull(row.arrivalMark)
            assertNull(row.location)
            assertNull(row.sos)
            check(row)
            assertEquals(16, database.openHelper.readableDatabase.version)
        } finally {
            database.close()
        }
    }

    /** База по сохранённой схеме [version] с одной строкой. */
    private fun createVersion(version: Int, file: File, extra: Map<String, String>) {
        val saved = File("schemas/${HistoryDatabase::class.java.name}/$version.json").readText()
        val schema = Json.parseToJsonElement(saved)
            .jsonObject.getValue("database").jsonObject
        val old = SQLiteDatabase.openOrCreateDatabase(file, null)
        val values = ContentValues()
        for (entity in schema.getValue("entities").jsonArray.map { it.jsonObject }) {
            val table = entity.getValue("tableName").jsonPrimitive.content
            old.execSQL(entity.getValue("createSql").jsonPrimitive.content.replace(TABLE, table))
            entity["indices"]?.jsonArray?.forEach { index ->
                old.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.replace(TABLE, table))
            }
            if (table != "messages") continue
            // Обязательные поля без значения по умолчанию заполняются по типу.
            for (field in entity.getValue("fields").jsonArray.map { it.jsonObject }) {
                if (field["notNull"]?.jsonPrimitive?.content != "true") continue
                val name = field.getValue("columnName").jsonPrimitive.content
                val isText = field.getValue("affinity").jsonPrimitive.content == "TEXT"
                if (isText) values.put(name, "x") else values.put(name, 1)
            }
        }
        values.put("text", "Я дома")
        values.put("arrival", 1)
        values.put("deleted", 0)
        extra.forEach { (name, value) -> values.put(name, value) }
        old.insertOrThrow("messages", null, values)
        old.version = version
        old.close()
    }

    private companion object {
        /** Место имени таблицы в сохранённой схеме. */
        const val TABLE = "\${TABLE_NAME}"

        /** Операция календаря, как её хранит строка. */
        const val CALENDAR = """{"id":"e1","op":"o1","rev":1}"""
    }
}
