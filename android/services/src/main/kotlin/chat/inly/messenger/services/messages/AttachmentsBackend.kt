/*
 * AttachmentsBackend.kt
 * Inly Android · Services · Сообщения · Сервер
 *
 * Что делает: описывает маршруты вложений сервера: создать загрузку, отправить часть, скачать файл, подтвердить
 * «сохранил» (сервер стирает файл).
 * Зачем: часть уходит сырыми байтами, а скачивание — файлом: JSON-клиент «Общения» этого не умеет, поэтому маршруты
 * вложений лежат отдельно; файл грузится частями ≤ 768 КБ (ADR-0037 iOS).
 * Связи: реализует HttpAttachmentsBackend; пользуется MessagesAttachments; аналог на iOS —
 * BackendSessionClient+Attachments.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.services.backend.BackendResult

/** Вложения на сервере. */
internal interface AttachmentsBackend {
    /** Создаёт загрузку по описанию [upload]: id и размер части. */
    suspend fun create(upload: AttachmentUpload): BackendResult<AttachmentSlot>

    /** Отправляет часть [index] (с нуля, по порядку) файла [id]; `true` — файл загружен целиком и проверен. */
    suspend fun uploadPart(id: String, index: Int, bytes: ByteArray): BackendResult<Boolean>

    /** Скачивает файл вложения [id]. */
    suspend fun download(id: String): BackendResult<ByteArray>

    /** Подтверждает «сохранил у себя» (или отмену неотправленного): сервер стирает файл. */
    suspend fun confirm(id: String): BackendResult<Unit>
}
