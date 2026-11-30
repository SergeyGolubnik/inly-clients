/*
 * HttpCallBackend.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: отправляет запросы звонков через клиент сервера Inly: создание, ответ, отклонение, отбой, состояние,
 * «Перезвонить мне», блок гостя. Токен устройства и повтор после 401 — у HttpBackendClient.
 * Зачем: HttpBackendClient не растёт сверх лимита класса (detekt), а маршруты звонков лежат вместе. Создание звонка
 * повторяется один раз тем же `client_id`, если ответ потерялся или тело не разобрать: сервер вернёт уже созданный
 * звонок, и он не останется «сиротой», занимающим устройство (ERR-0218 iOS: следующий звонок получал «занято» до 5
 * мин).
 * Связи: реализует CallBackend; пользуется AuthorizedGateway, DTO backend/dto/CallDto; тест — HttpCallBackendTest.
 * Аналог на iOS — BackendSessionClient+Calls.swift.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.CallAnswerResponse
import chat.inly.messenger.services.backend.dto.CallCreateBody
import chat.inly.messenger.services.backend.dto.CallCreateResponse
import chat.inly.messenger.services.backend.dto.CallToBody
import chat.inly.messenger.services.backend.map
import chat.inly.messenger.services.call.video.VideoIceConfig
import kotlinx.serialization.DeserializationStrategy

/**
 * Маршруты звонков поверх клиента сервера.
 *
 * @property gateway запросы с токеном устройства: HttpBackendClient.gateway.
 * @property token токен устройства для реле: HttpBackendClient.relayToken.
 */
internal class HttpCallBackend(
    private val gateway: AuthorizedGateway,
    private val token: suspend () -> BackendResult<String>,
) : CallBackend {
    /** Создаёт звонок; потерянный ответ или нечитаемое тело — один повтор тем же `client_id`. */
    override suspend fun create(request: CallRequest): BackendResult<CallTicket> {
        // Тело запроса и первая попытка.
        val body = BackendJson.format.encodeToString(CallCreateBody.serializer(), request.toBody())
        val first = createOnce(body)
        val retryable = first is BackendResult.Failure &&
            (first.error == BackendError.Network || first.error == BackendError.Malformed)
        if (!retryable) return first
        AppLog.note("звонок: ответ на создание не получен — повторяю тем же client_id")
        return createOnce(body)
    }

    /** Отвечает на звонок: сервер возвращает адрес реле. */
    override suspend fun answer(callId: String): BackendResult<String> =
        decode("${BackendEndpoint.CALLS}/$callId/answer", "{}", CallAnswerResponse.serializer()).map { it.wsUrl }

    /** Отклоняет; ответ не важен — повтор безопасен. */
    override suspend fun decline(callId: String) {
        gateway.send(POST, "${BackendEndpoint.CALLS}/$callId/decline", "{}", binary = false)
    }

    /** Кладёт трубку; ответ не важен — повтор безопасен. */
    override suspend fun hangup(callId: String) {
        gateway.send(POST, "${BackendEndpoint.CALLS}/$callId/hangup", "{}", binary = false)
    }

    /** Состояние звонка. */
    override suspend fun state(callId: String): BackendResult<CallServerState> =
        when (val sent = gateway.send(GET, "${BackendEndpoint.CALLS}/$callId", null, binary = false)) {
            is BackendResult.Failure -> sent
            is BackendResult.Success -> CallSignalParser.state(sent.value)?.let { BackendResult.Success(it) }
                ?: BackendResult.Failure(BackendError.Malformed)
        }

    /** Блок гостя звонка. */
    override suspend fun blockPeer(callId: String): BackendResult<Unit> =
        gateway.send(POST, "${BackendEndpoint.CALLS}/$callId/block", "{}", binary = false).map { }

    /** ICE-серверы живого звонка (`GET /v1/calls/:id/ice_servers`). */
    override suspend fun iceServers(callId: String): BackendResult<VideoIceConfig> =
        when (val sent = gateway.send(GET, "${BackendEndpoint.CALLS}/$callId/ice_servers", null, binary = false)) {
            is BackendResult.Failure -> sent
            is BackendResult.Success -> VideoIceConfig.parse(sent.value)?.let { BackendResult.Success(it) }
                ?: BackendResult.Failure(BackendError.Malformed)
        }

    /** Токен устройства для реле. */
    override suspend fun relayToken(): BackendResult<String> = token()

    /** Одна попытка `POST /v1/calls`. */
    private suspend fun createOnce(body: String): BackendResult<CallTicket> =
        decode(BackendEndpoint.CALLS, body, CallCreateResponse.serializer()).map { it.toTicket() }

    /** `POST` на [path] с телом [body] и разбор удачного ответа в [strategy]. */
    private suspend fun <T> decode(path: String, body: String, strategy: DeserializationStrategy<T>): BackendResult<T> =
        when (val sent = gateway.send(POST, path, body, binary = false)) {
            is BackendResult.Failure -> sent
            is BackendResult.Success -> try {
                BackendResult.Success(BackendJson.format.decodeFromString(strategy, sent.value))
            } catch (_: IllegalArgumentException) {
                AppLog.note("звонок: ответ сервера не разобран")
                BackendResult.Failure(BackendError.Malformed)
            }
        }

    /** Тело `POST /v1/calls` по заявке. */
    private fun CallRequest.toBody(): CallCreateBody = CallCreateBody(
        clientId = clientId,
        to = when (val goal = target) {
            is CallTarget.Contact -> CallToBody(contactId = goal.id)
            is CallTarget.Link -> CallToBody(link = true, code = goal.code)
        },
        label = label?.takeIf(String::isNotBlank),
        previewName = if (target is CallTarget.Link) previewName else null,
        kind = if (video) CallCreateBody.KIND_VIDEO else CallCreateBody.KIND_AUDIO,
    )

    /** Билет звонка из ответа сервера. */
    private fun CallCreateResponse.toTicket(): CallTicket = CallTicket(
        callId = callId.lowercase(),
        state = state,
        relayUrl = wsUrl,
        link = url,
        code = code,
        free = free,
        maxSeconds = maxSeconds,
    )

    /** Методы запросов звонков. */
    private companion object {
        /** Чтение. */
        const val GET = "GET"

        /** Создание и действия. */
        const val POST = "POST"
    }
}
