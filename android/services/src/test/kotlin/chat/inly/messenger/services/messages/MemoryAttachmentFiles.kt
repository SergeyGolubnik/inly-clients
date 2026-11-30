/*
 * MemoryAttachmentFiles.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: папка вложений в памяти для тестов: имя → байты; настоящие файлы создаёт только метод `file`
 * (временная папка).
 * Зачем: проверять загрузку, скачивание и очистку вложений без диска.
 * Связи: подменяет AttachmentFiles в тестах MessagesStore и вложений.
 */

package chat.inly.messenger.services.messages

import java.io.File
import java.io.InputStream

/**
 * Вложения в памяти.
 *
 * @property folder временная папка теста для `file`.
 */
internal class MemoryAttachmentFiles(private val folder: File) : AttachmentFiles {
    /** Содержимое: имя → байты. */
    val stored: MutableMap<String, ByteArray> = mutableMapOf()

    /** Сколько файлов создано (для имён). */
    private var counter = 0

    /** Сохраняет поток. */
    override fun save(input: InputStream, extension: String, fileName: String?): String =
        write(input.readBytes(), extension, fileName)

    /** Сохраняет байты под именем `f<n>.<расширение>` или `f<n>/<имя>`. */
    override fun write(bytes: ByteArray, extension: String, fileName: String?): String {
        counter += 1
        // Имя файла в папке.
        val name = if (fileName != null) "f$counter/$fileName" else "f$counter.$extension"
        stored[name] = bytes
        return name
    }

    /** Файл с содержимым в папке теста. */
    override fun file(name: String): File = File(folder, name.replace('/', '_')).also { file ->
        stored[name]?.let(file::writeBytes)
    }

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

    /** Сумма размеров. */
    override fun totalSize(): Long = stored.values.sumOf { it.size.toLong() }

    /** Очистка. */
    override fun removeAll() {
        stored.clear()
    }
}
