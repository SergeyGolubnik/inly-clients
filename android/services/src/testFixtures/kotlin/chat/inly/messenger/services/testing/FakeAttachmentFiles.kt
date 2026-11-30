/*
 * FakeAttachmentFiles.kt
 * Inly Android · Services · Тестовые фейки
 *
 * Что делает: папка вложений в памяти: имя → байты; `file` отдаёт несуществующий путь.
 * Зачем: ViewModel чата проверяется без диска.
 * Связи: подменяет AttachmentFiles; боевая реализация — FileAttachmentFiles (внутри :services).
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.messages.AttachmentFiles
import java.io.File
import java.io.InputStream

/** Папка вложений в памяти. */
public class FakeAttachmentFiles : AttachmentFiles {
    /** Содержимое. */
    public val stored: MutableMap<String, ByteArray> = mutableMapOf()

    /** Сколько файлов создано. */
    private var counter = 0

    /** Сохраняет поток. */
    override fun save(input: InputStream, extension: String, fileName: String?): String =
        write(input.readBytes(), extension, fileName)

    /** Сохраняет байты. */
    override fun write(bytes: ByteArray, extension: String, fileName: String?): String {
        counter += 1
        // Имя файла.
        val name = if (fileName != null) "f$counter/$fileName" else "f$counter.$extension"
        stored[name] = bytes
        return name
    }

    /** Путь. */
    override fun file(name: String): File = File("/fake/$name")

    /** Удаление. */
    override fun remove(name: String) {
        stored.remove(name)
    }

    /** Копия. */
    override fun duplicate(name: String): String? =
        stored[name]?.let { bytes ->
            // Имя документа в подпапке; у обычного файла его нет.
            val document = name.takeIf { it.contains('/') }?.substringAfter('/')
            write(bytes, name.substringAfterLast('.', ""), document)
        }

    /** Размер. */
    override fun totalSize(): Long = stored.values.sumOf { it.size.toLong() }

    /** Очистка. */
    override fun removeAll() {
        stored.clear()
    }
}
