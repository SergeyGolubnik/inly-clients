/*
 * HttpAvatarBackend.kt
 * Inly Android · Services · Общение · Фото профиля
 *
 * Что делает: отправляет запросы фото профиля: версия, своё фото, загрузка JPEG в base64, удаление, фото контакта.
 * Фото приходит файлом (base64 от транспорта) и расшифровывается в байты; `404` значит «фото нет».
 * Зачем: HttpCommunicationBackend остаётся в пределах detekt, а работа с файлами лежит отдельно.
 * Связи: реализует AvatarBackend; пользуется AuthorizedGateway и DTO ProfileDto.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.AvatarUploadRequest
import chat.inly.messenger.services.backend.dto.AvatarVersionResponse
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.map
import java.net.HttpURLConnection
import java.util.Base64

/**
 * Фото профиля через клиент сервера.
 *
 * @property gateway запросы с токеном устройства: HttpBackendClient.gateway.
 */
internal class HttpAvatarBackend(private val gateway: AuthorizedGateway) : AvatarBackend {
    /** Версия своего фото. */
    override suspend fun profileAvatarVersion(): BackendResult<Int?> =
        gateway.call(GET, BackendEndpoint.PROFILE, null, AvatarVersionResponse.serializer())
            .map(AvatarVersionResponse::avatarVersion)

    /** Своё фото; `404` — фото на сервере нет. */
    override suspend fun myAvatar(): BackendResult<ByteArray?> = file(BackendEndpoint.PROFILE_AVATAR)

    /** Загрузка фото: JPEG в base64 в теле. */
    override suspend fun uploadAvatar(jpeg: ByteArray): BackendResult<Int?> {
        // Тело запроса: фото одной строкой base64.
        val body = BackendJson.format.encodeToString(
            AvatarUploadRequest.serializer(),
            AvatarUploadRequest(image = Base64.getEncoder().encodeToString(jpeg)),
        )
        return gateway.call(PUT, BackendEndpoint.PROFILE_AVATAR, body, AvatarVersionResponse.serializer())
            .map(AvatarVersionResponse::avatarVersion)
    }

    /** Убирает своё фото. */
    override suspend fun deleteAvatar(): BackendResult<Unit> =
        gateway.call(DELETE, BackendEndpoint.PROFILE_AVATAR, null, AvatarVersionResponse.serializer()).map { }

    /** Фото контакта; `404` — фото нет. */
    override suspend fun contactAvatar(id: String): BackendResult<ByteArray?> =
        file("${BackendEndpoint.CONTACTS}/$id/avatar")

    /** Скачивает файл [path]: успех — байты, `404` — `null`, остальное — отказ. */
    private suspend fun file(path: String): BackendResult<ByteArray?> =
        when (val reply = gateway.send(GET, path, null, binary = true)) {
            is BackendResult.Success -> decodeFile(reply.value)
            is BackendResult.Failure -> {
                // Отказ сервера: 404 значит «фото нет», а не ошибку.
                val http = reply.error as? BackendError.Http
                if (http?.status == HttpURLConnection.HTTP_NOT_FOUND) BackendResult.Success(null) else reply
            }
        }

    /** Байты файла из base64 транспорта; непонятное тело — `Malformed`. */
    private fun decodeFile(base64: String): BackendResult<ByteArray?> =
        try {
            BackendResult.Success(Base64.getDecoder().decode(base64))
        } catch (_: IllegalArgumentException) {
            AppLog.note("общение: файл ответа не разобран")
            BackendResult.Failure(BackendError.Malformed)
        }

    /** Методы запросов фото. */
    private companion object {
        /** Чтение. */
        const val GET = "GET"

        /** Замена (загрузка фото). */
        const val PUT = "PUT"

        /** Удаление. */
        const val DELETE = "DELETE"
    }
}
