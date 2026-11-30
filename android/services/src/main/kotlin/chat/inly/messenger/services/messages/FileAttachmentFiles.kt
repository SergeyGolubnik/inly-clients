/*
 * FileAttachmentFiles.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: хранит файлы вложений в папке приложения (`filesDir/attachments`): файл `<uuid>.<расширение>` или
 * документ `<uuid>/<исходное имя>`; имя не может выйти за пределы папки.
 * Зачем: папка приложения исключена из резервных копий (`dataExtractionRules`), файлы видны только приложению;
 * системные просмотрщики получают их через FileProvider.
 * Связи: реализует AttachmentFiles; создаёт ServicesGraph.
 */

package chat.inly.messenger.services.messages

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.UUID

/**
 * Папка файлов вложений.
 *
 * @property directory папка (создаётся при первой записи).
 */
internal class FileAttachmentFiles(private val directory: File) : AttachmentFiles {
    /** Сохраняет поток новым файлом. */
    override fun save(input: InputStream, extension: String, fileName: String?): String {
        // Новое имя и файл под него.
        val name = reserve(extension, fileName)
        val target = file(name)
        target.parentFile?.mkdirs()
        target.outputStream().use { output -> input.copyTo(output) }
        return name
    }

    /** Сохраняет байты новым файлом. */
    override fun write(bytes: ByteArray, extension: String, fileName: String?): String =
        save(ByteArrayInputStream(bytes), extension, fileName)

    /** Файл по имени; имя вне папки заменяется несуществующим файлом внутри неё. */
    override fun file(name: String): File {
        // Кандидат и его место относительно папки.
        val candidate = File(directory, name)
        return if (candidate.canonicalPath.startsWith(directory.canonicalPath + File.separator)) {
            candidate
        } else {
            File(directory, MISSING)
        }
    }

    /** Удаляет файл; у документа — всю подпапку. */
    override fun remove(name: String) {
        // Подпапка документа `<uuid>/<имя>` удаляется целиком.
        val parts = name.split('/')
        val target = if (parts.size == DOCUMENT_PARTS) file(parts.first()) else file(name)
        target.deleteRecursively()
    }

    /** Копирует файл: документ остаётся под исходным именем в новой подпапке. */
    override fun duplicate(name: String): String? {
        // Исходный файл; без него копировать нечего.
        val source = file(name).takeIf { it.isFile } ?: return null
        val fileName = name.takeIf { it.contains('/') }?.substringAfter('/')
        return source.inputStream().use { save(it, name.substringAfterLast('.', ""), fileName) }
    }

    /** Размер всех файлов с подпапками. */
    override fun totalSize(): Long = directory.walkTopDown().filter(File::isFile).sumOf(File::length)

    /** Удаляет папку целиком. */
    override fun removeAll() {
        directory.deleteRecursively()
    }

    /** Новое имя: `<uuid>.<расширение>` или `<uuid>/<исходное имя>` для документа. */
    private fun reserve(extension: String, fileName: String?): String {
        // Идентификатор файла.
        val id = UUID.randomUUID().toString()
        val clean = fileName?.takeIf { it.isNotBlank() && '/' !in it && '\\' !in it && it != ".." }
        if (clean != null) return "$id/$clean"
        // Расширение без точек, в нижнем регистре.
        val ext = extension.trim('.').lowercase()
        return if (ext.isEmpty()) id else "$id.$ext"
    }

    /** Значения папки. */
    private companion object {
        /** Имя несуществующего файла для недопустимых имён. */
        const val MISSING = ".missing"

        /** Части имени документа: подпапка и файл. */
        const val DOCUMENT_PARTS = 2
    }
}
