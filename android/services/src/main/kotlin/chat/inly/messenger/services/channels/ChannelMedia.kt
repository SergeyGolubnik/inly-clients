/*
 * ChannelMedia.kt
 * Inly Android · Services · Каналы
 *
 * Что делает: вложение поста канала (C-0073 Ф5.1): загрузка файла частями как вложения группы (`group_id`; шифр и ключ
 * кладёт SealedAttachmentsBackend), скачивание и расшифровка один раз в папку `channel_media`.
 * Зачем: ChannelService.send(attachmentId) ждёт уже загруженный файл; лента показывает фото поста с диска.
 * Связи: ChannelService, AttachmentsBackend (шифрованный), AttachmentKeys; как ChannelMedia.swift на iOS.
 */

package chat.inly.messenger.services.channels

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.e2e.AttachmentKeys
import chat.inly.messenger.services.groups.GroupFailure
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.messages.AttachmentSlot
import chat.inly.messenger.services.messages.AttachmentUpload
import chat.inly.messenger.services.messages.AttachmentsBackend
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * Вложения постов канала.
 *
 * @property server сервер вложений (шифрованный); `null` — вложения недоступны.
 * @property keys ключи вложений устройства.
 * @property dir папка расшифрованных файлов.
 */
internal class ChannelMedia(
    private val server: AttachmentsBackend?,
    private val keys: AttachmentKeys?,
    private val dir: File?,
) {
    /** Загружает [file] в группу [groupId]; итог — id вложения. Фото — `image/…`, прочее — файл с именем [name]. */
    suspend fun upload(groupId: String, file: File, mime: String, name: String?): GroupResult<String> {
        val backend = server ?: return GroupResult.Failed(GroupFailure.UNAVAILABLE)
        if (!file.exists()) return GroupResult.Failed(GroupFailure.OTHER)
        val kind = if (mime.startsWith("image/")) AttachmentKind.IMAGE else AttachmentKind.FILE
        val plain = ChatAttachment(kind = kind, mime = mime, size = file.length(), name = name)
        return when (val reply = backend.create(AttachmentUpload(GroupChat.key(groupId), plain))) {
            is BackendResult.Failure -> GroupResult.Failed(GroupFailure.from(reply.error))
            is BackendResult.Success -> try {
                file.inputStream().use { input -> sendParts(backend, reply.value, input) }
            } catch (error: IOException) {
                AppLog.note("каналы: файл вложения не прочитался (${error.javaClass.simpleName})")
                GroupResult.Failed(GroupFailure.OTHER)
            }
        }
    }

    /** Части [input] по порядку в место [slot]; `Done(id)` — сервер закрыл файл целиком. */
    private suspend fun sendParts(
        backend: AttachmentsBackend,
        slot: AttachmentSlot,
        input: InputStream,
    ): GroupResult<String> {
        val buffer = ByteArray(slot.partBytes)
        var index = 0
        var complete = false
        var count = fill(input, buffer)
        while (count > 0) {
            val part = if (count == buffer.size) buffer else buffer.copyOf(count)
            when (val reply = backend.uploadPart(slot.id, index, part)) {
                is BackendResult.Failure -> return GroupResult.Failed(GroupFailure.from(reply.error))
                is BackendResult.Success -> complete = reply.value
            }
            index++
            count = fill(input, buffer)
        }
        return if (complete) GroupResult.Done(slot.id) else GroupResult.Failed(GroupFailure.OTHER)
    }

    /** Заполняет [buffer] из [input] до конца буфера или файла (readNBytes — только с API 33); число байт. */
    private fun fill(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val read = input.read(buffer, total, buffer.size - total)
            if (read < 0) break
            total += read
        }
        return total
    }

    /** Файл вложения [attachmentId]: с диска или скачан и расшифрован (ключ пришёл с постом); `null` — нет. */
    suspend fun file(attachmentId: String): File? {
        val id = attachmentId.lowercase()
        val cached = dir?.takeIf { ID.matches(id) }?.let { File(it, id) }
        return when {
            cached == null -> null
            cached.exists() -> cached
            keys?.get(id) == null -> null
            else -> download(id, cached)
        }
    }

    /** Скачивает [id] в [target] через временный файл. */
    private suspend fun download(id: String, target: File): File? {
        val bytes = (server?.download(id) as? BackendResult.Success)?.value ?: return null
        return try {
            target.parentFile?.mkdirs()
            val temp = File(target.parentFile, "$id.part")
            temp.writeBytes(bytes)
            target.takeIf { temp.renameTo(it) }
        } catch (error: IOException) {
            AppLog.note("каналы: вложение не сохранилось (${error.javaClass.simpleName})")
            null
        }
    }

    /** Значения. */
    private companion object {
        /** id вложения — имя файла: только безопасные символы. */
        val ID = Regex("[0-9a-f-]{8,64}")
    }
}
