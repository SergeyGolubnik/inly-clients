/*
 * HttpAttachmentsBackend.kt
 * Inly Android · Services · Сообщения · Сервер
 *
 * Что делает: грузит вложение частями сырыми байтами, скачивает файл и подтверждает «сохранил» через клиент сервера.
 * Зачем: транспорт клиента передаёт байты через base64 (как фото профиля): часть ≤ 768 КБ и файл ≤ 25 МБ укладываются
 * в память телефона; токен устройства и повтор после 401 — у HttpBackendClient.
 * Связи: реализует AttachmentsBackend; пользуется AuthorizedGateway и DTO вложений.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.AttachmentCreateDto
import chat.inly.messenger.services.backend.dto.AttachmentSlotDto
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.PartResponseDto
import chat.inly.messenger.services.backend.map
import chat.inly.messenger.services.communication.call
import java.net.HttpURLConnection
import java.util.Base64

/**
 * Вложения поверх клиента сервера.
 *
 * @property gateway запросы с токеном устройства: HttpBackendClient.gateway.
 */
internal class HttpAttachmentsBackend(private val gateway: AuthorizedGateway) : AttachmentsBackend {
    /** Создание загрузки. */
    override suspend fun create(upload: AttachmentUpload): BackendResult<AttachmentSlot> {
        // Вложение и его свойства для тела запроса.
        val file = upload.attachment
        val body = BackendJson.format.encodeToString(
            AttachmentCreateDto.serializer(),
            AttachmentCreateDto(
                // Группа (C-0051): ключ чата `g:<id>` уходит как group_id.
                contactId = upload.contactId.takeUnless { GroupChat.isGroup(it) },
                groupId = GroupChat.groupId(upload.contactId),
                kind = file.kind.wire,
                mime = file.mime,
                size = file.size,
                name = file.name,
                durationMs = file.durationMs,
                width = file.width,
                height = file.height,
                encrypted = upload.encrypted.takeIf { it },
            ),
        )
        return gateway.call(POST, BackendEndpoint.MESSAGE_ATTACHMENTS, body, AttachmentSlotDto.serializer())
            .map(AttachmentSlotDto::toSlot)
    }

    /** Часть файла сырыми байтами; ответ — готов ли файл целиком. */
    override suspend fun uploadPart(id: String, index: Int, bytes: ByteArray): BackendResult<Boolean> {
        // Часть одной строкой base64: транспорт отправит её как сырые байты.
        val encoded = Base64.getEncoder().encodeToString(bytes)
        val path = "${BackendEndpoint.MESSAGE_ATTACHMENTS}/$id/parts/$index"
        return when (val reply = gateway.send(PUT, path, encoded, binary = false, rawBody = true)) {
            is BackendResult.Failure -> reply
            is BackendResult.Success -> try {
                // Ответ сервера на часть.
                val part = BackendJson.format.decodeFromString(PartResponseDto.serializer(), reply.value)
                BackendResult.Success(part.complete)
            } catch (_: IllegalArgumentException) {
                AppLog.note("вложения: ответ на часть не разобран")
                BackendResult.Failure(BackendError.Malformed)
            }
        }
    }

    /** Файл вложения. */
    override suspend fun download(id: String): BackendResult<ByteArray> =
        when (val reply = gateway.send(GET, "${BackendEndpoint.MESSAGE_ATTACHMENTS}/$id", null, binary = true)) {
            is BackendResult.Failure -> reply
            is BackendResult.Success -> try {
                BackendResult.Success(Base64.getDecoder().decode(reply.value))
            } catch (_: IllegalArgumentException) {
                AppLog.note("вложения: файл ответа не разобран")
                BackendResult.Failure(BackendError.Malformed)
            }
        }

    /** «Сохранил у себя»; `404` — файл уже стёрт, это тоже успех. */
    override suspend fun confirm(id: String): BackendResult<Unit> =
        when (val reply = gateway.send(DELETE, "${BackendEndpoint.MESSAGE_ATTACHMENTS}/$id", null, binary = false)) {
            is BackendResult.Success -> BackendResult.Success(Unit)
            is BackendResult.Failure -> {
                // Отказ сервера: `404` значит «уже стёрт».
                val http = reply.error as? BackendError.Http
                if (http?.status == HttpURLConnection.HTTP_NOT_FOUND) BackendResult.Success(Unit) else reply
            }
        }

    /** Методы запросов вложений. */
    private companion object {
        /** Чтение. */
        const val GET = "GET"

        /** Создание загрузки. */
        const val POST = "POST"

        /** Часть файла. */
        const val PUT = "PUT"

        /** Подтверждение. */
        const val DELETE = "DELETE"
    }
}
