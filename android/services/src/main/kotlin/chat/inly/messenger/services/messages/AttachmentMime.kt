/*
 * AttachmentMime.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: подбирает расширение файла вложения: у документа — из имени, иначе по типу содержимого.
 * Зачем: скачанный файл должен открываться системой (по расширению и типу), а типы вложений известны заранее — фото,
 * видео, голос, документы; незнакомый тип получает `bin`.
 * Связи: пользуется AttachmentTransfersImpl при скачивании; тест — AttachmentMimeTest. Без Android API: проверяется
 * юнит-тестом.
 */

package chat.inly.messenger.services.messages

/** Расширения вложений. */
internal object AttachmentMime {
    /** Расширение без точки для вложения с типом [mime] и именем [name]. */
    fun extension(mime: String, name: String?): String {
        // Расширение имени документа.
        val fromName = name?.substringAfterLast('.', "")?.takeIf { it.isNotEmpty() && it.length <= MAX_EXTENSION }
        return fromName?.lowercase() ?: BY_MIME[mime.substringBefore(';').trim().lowercase()] ?: DEFAULT
    }

    /** Расширение по умолчанию. */
    private const val DEFAULT = "bin"

    /** Самое длинное расширение из имени, которому верим. */
    private const val MAX_EXTENSION = 8

    /** Расширения по типам содержимого. */
    private val BY_MIME: Map<String, String> = mapOf(
        "image/jpeg" to "jpg",
        "image/png" to "png",
        "image/gif" to "gif",
        "image/webp" to "webp",
        "image/heic" to "heic",
        "image/heif" to "heif",
        "video/mp4" to "mp4",
        "video/quicktime" to "mov",
        "video/3gpp" to "3gp",
        "audio/mp4" to "m4a",
        "audio/m4a" to "m4a",
        "audio/aac" to "aac",
        "audio/mpeg" to "mp3",
        "audio/wav" to "wav",
        "application/pdf" to "pdf",
        "application/zip" to "zip",
        "text/plain" to "txt",
        "text/csv" to "csv",
        "application/msword" to "doc",
        "application/vnd.ms-excel" to "xls",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "pptx",
    )
}
