/*
 * AttachmentUploader.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: загружает файл своего вложения на сервер частями по порядку с прогрессом: создаёт место, шлёт части не
 * больше размера, который назвал сервер (768 КБ), следит, чтобы последняя часть закрыла файл. Уже загруженный файл
 * (повтор после сбоя самого сообщения) второй раз не грузится.
 * Зачем: ADR-0037 iOS — nginx пускает тело ≤ 1 МБ, поэтому файл ≤ 25 МБ идёт частями; прогресс виден в пузыре.
 * Связи: пользуется MessageSenderImpl; сервер — AttachmentsBackend; файл — AttachmentFiles; тест —
 * AttachmentUploaderTest; аналог на iOS — MessagesService+Attachments.uploadAttachment.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.messages.AttachmentTransfer
import chat.inly.messenger.services.backend.BackendResult
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * Загрузка вложений.
 *
 * @property core общая основа сообщений.
 */
internal class AttachmentUploader(private val core: MessagesCore) {
    /** Загружает файл вложения сообщения [clientId] контакта [contactId]; итог — id вложения на сервере. */
    suspend fun upload(clientId: String, contactId: String): MessageOutcome<String> {
        // Вложение и его файл на телефоне; id, если файл уже загружен.
        val attachment = core.parts.store.message(contactId, clientId)?.attachment
        val file = attachment?.localFile?.let { name -> core.parts.store.files?.file(name) }
        val existing = attachment?.serverId
        if (attachment == null || file == null || !file.exists()) {
            return MessageOutcome.Fail(MessageFailure.ATTACHMENT_MISSING)
        }
        if (existing != null && attachment.available) return MessageOutcome.Ok(existing)
        return when (val reply = core.parts.attachments.create(AttachmentUpload(contactId, attachment))) {
            is BackendResult.Failure -> MessageOutcome.Fail(MessageFailure.from(reply.error))
            is BackendResult.Success -> transfer(reply.value, file, clientId, contactId)
        }
    }

    /** Грузит [file] в место [slot] и отмечает вложение загруженным; итог — id вложения. */
    private suspend fun transfer(
        slot: AttachmentSlot,
        file: File,
        clientId: String,
        contactId: String,
    ): MessageOutcome<String> {
        core.parts.store.update(contactId, clientId) {
            it.copy(attachment = it.attachment?.copy(transfer = AttachmentTransfer.UPLOADING, progress = 0f))
        }
        // Части по порядку.
        val sent = try {
            file.inputStream().use { input -> sendParts(input, slot, file.length(), clientId, contactId) }
        } catch (error: IOException) {
            AppLog.note("вложения: файл не прочитался (${error.javaClass.simpleName})")
            MessageOutcome.Fail(MessageFailure.ATTACHMENT_MISSING)
        }
        if (sent is MessageOutcome.Fail) return sent
        core.parts.store.update(contactId, clientId) {
            it.copy(
                attachment = it.attachment?.copy(
                    serverId = slot.id,
                    available = true,
                    transfer = AttachmentTransfer.IDLE,
                ),
            )
        }
        AppLog.note("вложения: загружено (${file.length() / BYTES_PER_KB} КБ)")
        return MessageOutcome.Ok(slot.id)
    }

    /** Отправляет части потока [input] размером [total]; `Ok` — сервер закрыл файл целиком. */
    private suspend fun sendParts(
        input: InputStream,
        slot: AttachmentSlot,
        total: Long,
        clientId: String,
        contactId: String,
    ): MessageOutcome<Unit> {
        // Буфер части, номер части, сколько отправлено и закрыл ли сервер файл.
        val buffer = ByteArray(slot.partBytes)
        var index = 0
        var sent = 0L
        var complete = false
        while (true) {
            // Сколько прочитано и какая часть уходит (полный буфер или его начало).
            val count = fill(input, buffer)
            if (count == 0) break
            // Часть: полный буфер или его начало.
            val part = if (count == buffer.size) buffer else buffer.copyOf(count)
            when (val reply = core.parts.attachments.uploadPart(slot.id, index, part)) {
                is BackendResult.Failure -> return MessageOutcome.Fail(MessageFailure.from(reply.error))
                is BackendResult.Success -> complete = reply.value
            }
            sent += count
            index += 1
            // Доля загрузки.
            val progress = sent.toFloat() / total.coerceAtLeast(1L)
            core.parts.store.update(contactId, clientId) {
                it.copy(attachment = it.attachment?.copy(progress = progress))
            }
        }
        return if (complete) MessageOutcome.Ok(Unit) else MessageOutcome.Fail(MessageFailure.ATTACHMENT_INCOMPLETE)
    }

    /** Заполняет [buffer] из [input] до конца буфера или файла; возвращает число прочитанных байт. */
    private fun fill(input: InputStream, buffer: ByteArray): Int {
        // Сколько уже лежит в буфере.
        var filled = 0
        while (filled < buffer.size) {
            // Сколько прочитано за раз; конец файла — меньше нуля.
            val read = input.read(buffer, filled, buffer.size - filled)
            if (read < 0) break
            filled += read
        }
        return filled
    }

    /** Значения загрузки. */
    private companion object {
        /** Байт в килобайте: размер в журнале. */
        const val BYTES_PER_KB = 1024
    }
}
