/*
 * StubBackendTransport.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: отвечает на запросы регистрации, удаления данных, профиля пушей и касания пуша без сети: выдаёт токен
 * устройства и принимает профиль пушей (пушей не шлёт); «Общение», звонки и сообщения — StubCommunicationRoutes,
 * StubCallRoutes и StubMessagingRoutes.
 * Зачем: флаг запуска `stubBackend` — UI-тесты, скриншоты и проверка на эмуляторе не ходят в боевой сервер.
 * Подменяется только транспорт: идентичность устройства, секретное хранилище, DTO и клиент работают боевые.
 * В магазинной сборке этого файла нет — там `NoStubBackend.kt`.
 * Связи: реализует BackendTransport; выбирает ServicesGraph в режиме ServicesMode.STUB.
 */

package chat.inly.messenger.services.stub

import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendRequest
import chat.inly.messenger.services.backend.BackendResponse
import chat.inly.messenger.services.backend.BackendTransport
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.DeleteDto
import chat.inly.messenger.services.backend.dto.ErrorDto
import chat.inly.messenger.services.backend.dto.PushOpenedResponse
import chat.inly.messenger.services.backend.dto.PushRegisterRequest
import chat.inly.messenger.services.backend.dto.PushRegisterResponse
import java.net.HttpURLConnection

/** Транспорт сервера-заглушки отладочной сборки; `null` в магазинной сборке. */
internal fun stubBackendTransport(seedContact: Boolean): BackendTransport? = StubBackendTransport(seedContact)

/**
 * Сервер-заглушка.
 *
 * @param seedContact сервер уже знает одного контакта без приглашения (флаг запуска `stubContact`).
 */
internal class StubBackendTransport(
    seedContact: Boolean = false,
) : BackendTransport {
    /** Маршруты «Общения»: контакты, приглашения, блоки и фото (блок D). */
    private val communication = StubCommunicationRoutes(seedContact)

    /** Маршруты звонков: создание, ответ, отбой, ICE-серверы (блок E). */
    private val calls = StubCallRoutes()

    /** Маршруты сообщений: лента, отправка, вложения; собеседника играет заглушка (блок H). */
    private val messages = StubMessagingRoutes { frame -> StubDeviceChannelTransport.push(frame) }

    /** Отвечает по пути запроса так же, как боевой сервер по контракту. */
    override suspend fun execute(request: BackendRequest): BackendResponse {
        // Путь маршрута без адреса сервера.
        val path = request.url.substringAfter("://").substringAfter('/', missingDelimiterValue = "")
        return when (path) {
            BackendEndpoint.AUTH_CHALLENGE -> json("""{"challenge":"stub-challenge","expires_at":0}""")
            BackendEndpoint.AUTH_REGISTER -> json(
                """{"device_id":"$STUB_DEVICE_ID","account_id":"$STUB_DEVICE_ID",""" +
                    """"token":"$STUB_DEVICE_ID$TOKEN_SUFFIX","token_expires_at":0}""",
            )
            BackendEndpoint.AUTH_TOKEN -> json("""{"token":"$STUB_DEVICE_ID$TOKEN_SUFFIX","token_expires_at":0}""")
            BackendEndpoint.DELETE -> deleteDevice(request)
            BackendEndpoint.PUSH_REGISTER -> pushRegister(request)
            BackendEndpoint.PUSH_OPENED -> pushOpened(request)
            else -> communityRoute(request, path)
        }
    }

    /** Маршруты звонков и «Общения»; остальное — «не найдено». */
    private fun communityRoute(request: BackendRequest, path: String): BackendResponse =
        calls.respond(request, path) ?: communication.respond(request, path) ?: messages.respond(request, path)
            ?: refusal(HttpURLConnection.HTTP_NOT_FOUND, code = "not_found")

    /** «Удалить мои данные»: с токеном заглушки — удалено. */
    private fun deleteDevice(request: BackendRequest): BackendResponse {
        if (!isStubToken(request)) return refusal(HttpURLConnection.HTTP_UNAUTHORIZED, code = "unauthorized")
        return BackendResponse(
            HttpURLConnection.HTTP_OK,
            BackendJson.format.encodeToString(DeleteDto.serializer(), DeleteDto(deleted = true)),
        )
    }

    /** Удачный ответ с телом [body]. */
    private fun json(body: String): BackendResponse = BackendResponse(HttpURLConnection.HTTP_OK, body)

    /** Профиль пушей: принимается, как у боевого сервера, ничего не отправляется. */
    private fun pushRegister(request: BackendRequest): BackendResponse {
        if (!isStubToken(request)) return refusal(HttpURLConnection.HTTP_UNAUTHORIZED, code = "unauthorized")
        // Профиль из тела: ответ повторяет согласие и разрешение, как сервер.
        val profile = try {
            BackendJson.format.decodeFromString(PushRegisterRequest.serializer(), request.body.orEmpty())
        } catch (_: IllegalArgumentException) {
            return refusal(HttpURLConnection.HTTP_BAD_REQUEST, code = "bad_request")
        }
        return BackendResponse(
            HttpURLConnection.HTTP_OK,
            BackendJson.format.encodeToString(
                PushRegisterResponse.serializer(),
                PushRegisterResponse(ok = true, marketing = profile.marketing, authorized = profile.authorized),
            ),
        )
    }

    /** Касание пуша: заглушка пушей не шлёт, поэтому открытие не засчитывается. */
    private fun pushOpened(request: BackendRequest): BackendResponse {
        if (!isStubToken(request)) return refusal(HttpURLConnection.HTTP_UNAUTHORIZED, code = "unauthorized")
        return BackendResponse(
            HttpURLConnection.HTTP_OK,
            BackendJson.format.encodeToString(PushOpenedResponse.serializer(), PushOpenedResponse(counted = false)),
        )
    }

    /** Запрос пришёл с токеном, выданным этой заглушкой. */
    private fun isStubToken(request: BackendRequest): Boolean = request.bearer?.endsWith(TOKEN_SUFFIX) == true

    /** Отказ в форме контракта: статус и код. */
    private fun refusal(status: Int, code: String): BackendResponse =
        BackendResponse(status, BackendJson.format.encodeToString(ErrorDto.serializer(), ErrorDto(code)))

    /** Данные заглушки. */
    private companion object {
        /** Хвост токена заглушки: по нему она узнаёт свои токены. */
        const val TOKEN_SUFFIX = ".stub"

        /** Id устройства заглушки. */
        const val STUB_DEVICE_ID = "00000000-0000-4000-8000-000000000001"
    }
}
