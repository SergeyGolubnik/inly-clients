/*
 * HttpMessagePrivacy.kt
 * Inly Android · Services · Сообщения · Сервер
 *
 * Что делает: читает и меняет приватность сообщений через клиент сервера: `GET` и `PATCH /v1/messages/settings`.
 * Зачем: «Конфиденциальность в чатах» хранится на сервере — от неё зависят квитанции и «был в сети» у обеих сторон.
 * Связи: реализует MessagePrivacyService; пользуется AuthorizedGateway и MessagePrivacyDto.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.MessagePrivacyRequestDto
import chat.inly.messenger.services.backend.dto.MessagePrivacyResponseDto
import chat.inly.messenger.services.communication.call

/**
 * Приватность сообщений поверх клиента сервера.
 *
 * @property gateway запросы с токеном устройства: HttpBackendClient.gateway.
 */
internal class HttpMessagePrivacy(private val gateway: AuthorizedGateway) : MessagePrivacyService {
    /** Читает значения. */
    override suspend fun load(): MessagePrivacy? =
        answer(gateway.call(GET, BackendEndpoint.MESSAGES_SETTINGS, null, MessagePrivacyResponseDto.serializer()))

    /** Меняет значения; в теле только те поля, что заданы. */
    override suspend fun update(readReceipts: Boolean?, lastSeen: Boolean?): MessagePrivacy? {
        // Тело запроса по контракту.
        val body = BackendJson.format.encodeToString(
            MessagePrivacyRequestDto.serializer(),
            MessagePrivacyRequestDto(readReceipts, lastSeen),
        )
        return answer(
            gateway.call(PATCH, BackendEndpoint.MESSAGES_SETTINGS, body, MessagePrivacyResponseDto.serializer()),
        )
    }

    /** Значения из ответа; отказ — запись в журнал без подробностей и `null`. */
    private fun answer(result: BackendResult<MessagePrivacyResponseDto>): MessagePrivacy? = when (result) {
        is BackendResult.Success -> result.value.toPrivacy()
        is BackendResult.Failure -> {
            AppLog.note("сообщения: приватность не получена")
            null
        }
    }

    /** Методы запросов. */
    private companion object {
        /** Чтение. */
        const val GET = "GET"

        /** Частичное изменение. */
        const val PATCH = "PATCH"
    }
}
