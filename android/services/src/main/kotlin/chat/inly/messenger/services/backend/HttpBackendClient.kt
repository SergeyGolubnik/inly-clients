/*
 * HttpBackendClient.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: выполняет запросы к серверу Inly от имени устройства: получает токен устройства (регистрация — один
 * раз), подставляет его в запрос, после отказа 401 регистрируется заново и повторяет запрос один раз, разбирает
 * ответы и отказы.
 * Зачем: вся логика обмена — здесь и проверяется фейковым транспортом; исключения сети и JSON наружу не выходят.
 * Связи: реализует BackendClient и PushBackend (пуши, Фаза 6); транспорт — BackendTransport; идентичность —
 * DeviceIdentity; DTO — backend/dto; контракт — GlassesVoice `backend/API.md`. Аналог на iOS — BackendSessionClient
 * (+Push).
 */

package chat.inly.messenger.services.backend

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.dto.AuthChallengeResponse
import chat.inly.messenger.services.backend.dto.AuthRegisterRequest
import chat.inly.messenger.services.backend.dto.AuthRegisterResponse
import chat.inly.messenger.services.backend.dto.AuthTokenRequest
import chat.inly.messenger.services.backend.dto.AuthTokenResponse
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.ErrorDto
import chat.inly.messenger.services.backend.dto.PushRegisterRequest
import chat.inly.messenger.services.backend.dto.PushRegisterResponse
import chat.inly.messenger.services.push.PushBackend
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection

/**
 * Клиент сервера Inly поверх транспорта.
 *
 * @property transport отправляет запросы: сеть, заглушка или фейк.
 * @property identity идентичность устройства: UUID, отпечаток, токен.
 * @property baseUrl адрес сервера на момент запроса (разработчик может сменить его в настройках).
 * @property onNetworkFailure сетевой сбой запроса на адрес: каталог серверов переключается на следующий (C-0010).
 * @property platform платформа клиента, чтобы отличать удаление аккаунта от отвязки компьютера.
 */
internal class HttpBackendClient(
    private val transport: BackendTransport,
    private val identity: DeviceIdentity,
    private val baseUrl: suspend () -> String,
    private val onNetworkFailure: (String) -> Unit = {},
    private val platform: String = BackendEndpoint.PLATFORM,
) : BackendClient, PushBackend {
    /** Подтверждаем именно сохранённый id, минуя авторегистрацию и повтор после 401 для обычных запросов. */
    override suspend fun deleteDevice(): BackendResult<Unit> =
        identity.deleteCurrent(
            primary = platform == BackendEndpoint.PLATFORM,
            signIn = ::signIn,
            send = ::deleteAuthorized,
        )

    /** Успех требует логического true, строка "true" или пустой ответ не подтверждают удаление. */
    private suspend fun deleteAuthorized(token: String): BackendResult<Unit> {
        // Единственная отправка от имени только что проверенного устройства.
        val request = BackendRequest(POST, url(BackendEndpoint.DELETE), bearer = token, body = "{}")
        return when (val sent = send(request)) {
            is BackendResult.Failure -> sent
            is BackendResult.Success -> when (val reply = decode(JsonObject.serializer(), sent.value)) {
                is BackendResult.Failure -> reply
                is BackendResult.Success ->
                    if (reply.value["deleted"] == JsonPrimitive(true)) {
                        BackendResult.Success(Unit)
                    } else {
                        malformed()
                    }
            }
        }
    }

    /** Профиль пушей с токеном устройства; тело ответа проверяется, но не нужно. */
    override suspend fun registerPush(profile: PushRegisterRequest): BackendResult<Unit> {
        // Тело профиля.
        val body = BackendJson.format.encodeToString(PushRegisterRequest.serializer(), profile)
        return request(POST, BackendEndpoint.PUSH_REGISTER, body, PushRegisterResponse.serializer()).map { }
    }

    /**
     * Запросы «Общения» с токеном устройства: путь, метод и повтор после 401 те же, что у остальных запросов клиента.
     * Свойство, а не метод: у класса уже предел функций (detekt), а «Общение» живёт в своих классах.
     */
    val gateway: AuthorizedGateway = object : AuthorizedGateway {
        /** Запрос с токеном устройства: тот же путь, что у остальных запросов клиента. */
        override suspend fun send(
            method: String,
            path: String,
            body: String?,
            binary: Boolean,
            rawBody: Boolean,
        ): BackendResult<String> = authorized(method, path, body, binary = binary, rawBody = rawBody)
    }

    /**
     * Токен устройства для подпротокола реле звонка (регистрация, если токена ещё нет). Свойство, а не метод: у класса
     * предел функций (detekt).
     */
    val relayToken: suspend () -> BackendResult<String> = { identity.tokenOrRegister(::register) }

    /**
     * Новый токен вместо отвергнутого сервером (401): для запросов потоком, которые идут мимо [BackendTransport] и
     * повторяют себя сами (чат Inly, блок I).
     */
    val renewedToken: suspend (String) -> BackendResult<String> = { rejected ->
        identity.clearToken(ifEqual = rejected)
        identity.tokenOrRegister(::register)
    }

    /**
     * Маршруты входа без токена (восстановление по фразе, C-0050): `POST` с телом JSON. Свойство, а не метод: у класса
     * предел функций (detekt).
     */
    val anonymousPost: suspend (String, String) -> BackendResult<String> = { path, body -> post(path, body) }

    /** Маршруты без токена: `GET` (опрос переноса по QR, C-0065). */
    val anonymousGet: suspend (String) -> BackendResult<String> = { path ->
        send(BackendRequest(method = "GET", url = url(path)))
    }

    /** Запрос с токеном устройства и разбор удачного ответа в [strategy]; [timeoutSeconds] — свой срок. */
    private suspend fun <T> request(
        method: String,
        path: String,
        body: String?,
        strategy: DeserializationStrategy<T>,
        timeoutSeconds: Long? = null,
    ): BackendResult<T> = when (val sent = authorized(method, path, body, timeoutSeconds)) {
        is BackendResult.Failure -> sent
        is BackendResult.Success -> decode(strategy, sent.value)
    }

    /** Запрос с токеном устройства: сохранённым или только что полученным регистрацией; [binary] — ответ файлом. */
    private suspend fun authorized(
        method: String,
        path: String,
        body: String?,
        timeoutSeconds: Long? = null,
        binary: Boolean = false,
        rawBody: Boolean = false,
    ): BackendResult<String> =
        when (val registered = identity.tokenOrRegister(::register)) {
            is BackendResult.Failure -> registered
            is BackendResult.Success -> {
                // Запрос и его первый итог.
                val request = BackendRequest(method, url(path), registered.value, body, timeoutSeconds, binary, rawBody)
                val first = send(request)
                if (first.isUnauthorized()) retryAfterRegistration(request, rejected = registered.value) else first
            }
        }

    /**
     * Повтор после отказа 401: сервер забыл устройство («Удалить мои данные», смена секрета). Отвергнутый токен
     * сбрасывается, устройство регистрируется заново, запрос повторяется один раз — новый отказ возвращается.
     */
    private suspend fun retryAfterRegistration(request: BackendRequest, rejected: String): BackendResult<String> {
        AppLog.note("сервер не принял токен: вход заново")
        identity.clearToken(ifEqual = rejected)
        return when (val registered = identity.tokenOrRegister(::register)) {
            is BackendResult.Failure -> registered
            is BackendResult.Success -> send(request.copy(bearer = registered.value))
        }
    }

    /**
     * Вход по ключу устройства (C-0009): известное устройство берёт новый токен подписью challenge, новое —
     * регистрируется (ADR-028). После запроса удаления регистрировать другой аккаунт нельзя.
     */
    private suspend fun register(requiredId: String?): BackendResult<String> {
        // Id устройства, если оно уже регистрировалось.
        val known = requiredId ?: identity.deviceId()?.value
        if (known != null) {
            // Итог входа известного устройства.
            val signed = signIn(known)
            if (requiredId != null || !signed.isRevoked()) return signed
            identity.setDeviceId(null)
        }
        // Одноразовый challenge сервера.
        val challenge = when (val c = challenge()) {
            is BackendResult.Failure -> return c
            is BackendResult.Success -> c.value
        }
        // Открытый ключ устройства.
        val publicKey = identity.publicKey()
        // Тело запроса входа.
        val request = AuthRegisterRequest(
            publicKey = publicKey,
            challenge = challenge,
            signature = identity.sign(challenge, publicKey),
            platform = platform,
        )
        // Тело запроса текстом.
        val body = BackendJson.format.encodeToString(AuthRegisterRequest.serializer(), request)
        return when (val sent = post(BackendEndpoint.AUTH_REGISTER, body)) {
            is BackendResult.Failure -> sent
            is BackendResult.Success -> decode(AuthRegisterResponse.serializer(), sent.value).map { response ->
                identity.setDeviceId(response.deviceId)
                AppLog.note("устройство зарегистрировано на сервере")
                response.token
            }
        }
    }

    /** Новый токен для известного устройства по подписи challenge. */
    private suspend fun signIn(deviceId: String): BackendResult<String> {
        // Одноразовый challenge сервера.
        val challenge = when (val c = challenge()) {
            is BackendResult.Failure -> return c
            is BackendResult.Success -> c.value
        }
        // Тело запроса входа.
        val request = AuthTokenRequest(
            deviceId = deviceId,
            challenge = challenge,
            signature = identity.sign(challenge, deviceId),
        )
        // Тело запроса текстом.
        val body = BackendJson.format.encodeToString(AuthTokenRequest.serializer(), request)
        return when (val sent = post(BackendEndpoint.AUTH_TOKEN, body)) {
            is BackendResult.Failure -> sent
            is BackendResult.Success -> decode(AuthTokenResponse.serializer(), sent.value).map { it.token }
        }
    }

    /** Одноразовый challenge сервера. */
    private suspend fun challenge(): BackendResult<String> =
        when (val sent = post(BackendEndpoint.AUTH_CHALLENGE, "{}")) {
            is BackendResult.Failure -> sent
            is BackendResult.Success -> decode(AuthChallengeResponse.serializer(), sent.value).map { it.challenge }
        }

    /** POST без токена (маршруты входа). */
    private suspend fun post(path: String, body: String): BackendResult<String> =
        send(BackendRequest(method = POST, url = url(path), body = body))

    /** Отказ входа — сервер не знает устройство. */
    private fun BackendResult<String>.isRevoked(): Boolean =
        this is BackendResult.Failure && (error as? BackendError.Http)?.code == BackendErrorCode.DEVICE_REVOKED

    /** Отправляет запрос: успех — тело ответа, отказ сервера и обрыв сети — ошибка. */
    private suspend fun send(request: BackendRequest): BackendResult<String> {
        // Ответ сервера; исключение ввода-вывода превращается в ошибку сети.
        val response = try {
            transport.execute(request)
        } catch (error: IOException) {
            AppLog.note("сервер недоступен (${error.javaClass.simpleName})")
            onNetworkFailure(request.url)
            return BackendResult.Failure(BackendError.Network)
        }
        if (response.status in SUCCESS_STATUSES) return BackendResult.Success(response.body)
        return BackendResult.Failure(httpError(response))
    }

    /** Разбирает отказ сервера: код, текст и срок повтора; тело без JSON даёт отказ без кода. */
    private fun httpError(response: BackendResponse): BackendError.Http {
        // Тело отказа, если это JSON контракта.
        val dto = try {
            BackendJson.format.decodeFromString(ErrorDto.serializer(), response.body)
        } catch (_: IllegalArgumentException) {
            null
        }
        return BackendError.Http(
            status = response.status,
            code = BackendErrorCode.fromRaw(dto?.code),
            message = dto?.error.orEmpty(),
            retryAfterSeconds = dto?.retryAfterSeconds,
            mismatch = dto?.mismatch(),
        )
    }

    /** Разбирает тело удачного ответа; непонятное тело — ошибка `Malformed`, а не исключение. */
    private fun <T> decode(strategy: DeserializationStrategy<T>, body: String): BackendResult<T> =
        try {
            BackendResult.Success(BackendJson.format.decodeFromString(strategy, body))
        } catch (_: IllegalArgumentException) {
            malformed()
        }

    /** Ошибка «ответ не разобран» с записью в журнале. */
    private fun malformed(): BackendResult.Failure {
        AppLog.note("ответ сервера не разобран")
        return BackendResult.Failure(BackendError.Malformed)
    }

    /** Полный адрес маршрута: адрес сервера без завершающего слэша и путь. */
    private suspend fun url(path: String): String = "${baseUrl().trimEnd('/')}/$path"

    /** Итог — отказ 401: сервер не узнал токен устройства. */
    private fun BackendResult<String>.isUnauthorized(): Boolean =
        this is BackendResult.Failure && (error as? BackendError.Http)?.status == HttpURLConnection.HTTP_UNAUTHORIZED

    /** Постоянные значения запросов. */
    private companion object {
        /** Метод чтения. */
        const val GET = "GET"

        /** Метод записи. */
        const val POST = "POST"

        /** Статусы удачного ответа. */
        val SUCCESS_STATUSES = HttpURLConnection.HTTP_OK until HttpURLConnection.HTTP_MULT_CHOICE
    }
}
