/*
 * GatewayDecoding.kt
 * Inly Android · Services · Общение · Сервер
 *
 * Что делает: общий разбор ответов «Общения»: запрос через AuthorizedGateway и разбор тела JSON по стратегии.
 * Зачем: HttpCommunicationBackend и HttpAvatarBackend разбирают ответы одинаково; непонятное тело — `Malformed`, а
 * не исключение.
 * Связи: пользуются HttpCommunicationBackend и HttpAvatarBackend; DTO — backend/dto.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.BackendJson
import kotlinx.serialization.DeserializationStrategy

/** Запрос с разбором удачного ответа в [strategy]; отказ сервера возвращается как есть. */
internal suspend fun <T> AuthorizedGateway.call(
    method: String,
    path: String,
    body: String?,
    strategy: DeserializationStrategy<T>,
): BackendResult<T> = when (val sent = send(method, path, body, binary = false)) {
    is BackendResult.Failure -> sent
    is BackendResult.Success -> try {
        BackendResult.Success(BackendJson.format.decodeFromString(strategy, sent.value))
    } catch (_: IllegalArgumentException) {
        AppLog.note("общение: ответ сервера не разобран")
        BackendResult.Failure(BackendError.Malformed)
    }
}
