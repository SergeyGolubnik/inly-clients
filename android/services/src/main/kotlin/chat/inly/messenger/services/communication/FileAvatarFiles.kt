/*
 * FileAvatarFiles.kt
 * Inly Android · Services · Общение · Фото профиля
 *
 * Что делает: хранит фото профиля файлами в папке `avatars/`: `me.jpg` и `c_<id>_v<версия>.jpg`.
 * Зачем: см. AvatarFiles; идентификатор контакта очищается до безопасного имени файла.
 * Связи: реализует AvatarFiles; папку выдаёт ServicesGraph (`filesDir/avatars`).
 */

package chat.inly.messenger.services.communication

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Файлы фото в папке.
 *
 * @property directory папка фото; создаётся при первой записи.
 * @property io диспетчер ввода-вывода.
 */
internal class FileAvatarFiles(private val directory: File, private val io: CoroutineDispatcher) : AvatarFiles {
    /** Своё фото. */
    override suspend fun readMine(): ByteArray? = read(File(directory, MINE))

    /** Сохранение своего фото. */
    override suspend fun writeMine(jpeg: ByteArray) {
        write(File(directory, MINE), jpeg)
    }

    /** Удаление своего фото. */
    override suspend fun deleteMine() {
        withContext(io) { File(directory, MINE).delete() }
    }

    /** Фото контакта нужной версии. */
    override suspend fun readContact(id: String, version: Int): ByteArray? = read(contactFile(id, version))

    /** Фото контакта; старые версии удаляются. */
    override suspend fun writeContact(id: String, version: Int, jpeg: ByteArray) {
        withContext(io) {
            directory.listFiles { file -> file.name.startsWith(contactPrefix(id)) }?.forEach(File::delete)
        }
        write(contactFile(id, version), jpeg)
    }

    /** Удаление папки с фото. */
    override suspend fun clear() {
        withContext(io) { directory.deleteRecursively() }
    }

    /** Файл фото контакта. */
    private fun contactFile(id: String, version: Int): File = File(directory, "${contactPrefix(id)}$version.jpg")

    /** Начало имени файла контакта: безопасный id и `_v`. */
    private fun contactPrefix(id: String): String = "c_${id.replace(UNSAFE, "_")}_v"

    /** Читает файл; нет файла или ошибка диска — `null`. */
    private suspend fun read(file: File): ByteArray? = withContext(io) {
        try {
            if (file.isFile) file.readBytes() else null
        } catch (_: IOException) {
            null
        }
    }

    /** Пишет файл, создавая папку; ошибка диска не поднимается — фото просто не закэшируется. */
    private suspend fun write(file: File, bytes: ByteArray) {
        withContext(io) {
            try {
                directory.mkdirs()
                file.writeBytes(bytes)
            } catch (_: IOException) {
                Unit
            }
        }
    }

    /** Имена файлов. */
    private companion object {
        /** Своё фото. */
        const val MINE = "me.jpg"

        /** Символы, которых нет в имени файла. */
        val UNSAFE = Regex("[^A-Za-z0-9-]")
    }
}
