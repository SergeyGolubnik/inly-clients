/*
 * FileAttachmentFilesTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет папку вложений: имя `<uuid>.<расширение>` и `<uuid>/<имя документа>`, размер, удаление
 * документа вместе с подпапкой, очистку и защиту от выхода за пределы папки.
 * Зачем: имя документа приходит от собеседника — путь вида `../` не должен вывести запись из папки.
 * Связи: проверяет FileAttachmentFiles на временной папке.
 */

package chat.inly.messenger.services.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Тесты папки вложений. */
class FileAttachmentFilesTest {
    /** Временная папка. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Папка вложений под тестом. */
    private val files: FileAttachmentFiles
        get() = FileAttachmentFiles(File(folder.root, "attachments"))

    /** Файл получает новое имя с расширением в нижнем регистре и читается обратно. */
    @Test
    fun writesFileUnderNewName() {
        // Когда: записан JPG.
        val name = files.write(byteArrayOf(1, 2, 3), ".JPG")

        // Тогда: имя оканчивается на .jpg, содержимое то же.
        assertTrue(name.endsWith(".jpg"))
        assertEquals(listOf<Byte>(1, 2, 3), files.file(name).readBytes().toList())
        assertEquals(3L, files.totalSize())
    }

    /** Документ лежит в своей подпапке под исходным именем; удаление убирает подпапку. */
    @Test
    fun documentKeepsOriginalNameInOwnFolder() {
        // Когда: записан документ.
        val name = files.write(byteArrayOf(9), "pdf", fileName = "Счёт.pdf")

        // Тогда: имя `<uuid>/Счёт.pdf`, файл существует.
        assertTrue(name.endsWith("/Счёт.pdf"))
        assertTrue(files.file(name).exists())

        // Когда: удалён.
        files.remove(name)

        // Тогда: ни файла, ни подпапки.
        assertFalse(files.file(name).exists())
        assertFalse(files.file(name).parentFile?.exists() ?: false)
    }

    /** Имя документа с путём не выводит запись из папки: файл получает обычное имя. */
    @Test
    fun hostileNamesStayInside() {
        // Когда: имя документа — попытка выйти из папки.
        val name = files.write(byteArrayOf(1), "bin", fileName = "../evil.txt")

        // Тогда: файл создан внутри папки под обычным именем.
        assertFalse(name.contains(".."))
        assertTrue(files.file(name).canonicalPath.startsWith(File(folder.root, "attachments").canonicalPath))
        // И запрос файла по чужому имени ведёт не наружу.
        assertFalse(files.file("../../outside").canonicalPath.startsWith(folder.root.canonicalPath + "/outside"))
    }

    /** Очистка убирает все файлы. */
    @Test
    fun removeAllEmptiesFolder() {
        // Дано: два файла.
        files.write(byteArrayOf(1), "a")
        files.write(byteArrayOf(2), "b")

        // Когда: всё очищено.
        files.removeAll()

        // Тогда: размер нулевой.
        assertEquals(0L, files.totalSize())
    }
}
