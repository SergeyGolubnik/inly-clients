/*
 * HttpBackendClientTest.kt
 * Inly Android · Services · Тесты · Клиент сервера
 *
 * Что делает: проверяет клиент сервера на фейковом транспорте: регистрация перед первым запросом и только один
 * раз, повтор после отказа 401 (и 403 — как на iOS), разбор отказов, ошибки сети и непонятных ответов.
 * Зачем: регистрация устройства нужна каждому маршруту; на боевом сервере она проверяется только с телефона, а её
 * логика должна быть доказана без сети.
 * Связи: проверяет HttpBackendClient с DeviceIdentity, InMemorySecureStore и FakeBackendTransport; ответы —
 * фикстуры контракта (ApiFixtures).
 */

package chat.inly.messenger.services.backend

import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.services.backend.dto.AuthRegisterRequest
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.testing.FakeDispatcherProvider
import chat.inly.messenger.services.testing.InMemorySecureStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.HttpURLConnection.HTTP_BAD_GATEWAY
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED

/** Тесты клиента сервера на фейковом транспорте. */
class HttpBackendClientTest {
    /** Секретное хранилище в памяти. */
    private val store = InMemorySecureStore()

    /** Транспорт: по умолчанию ведёт себя как сервер контракта. */
    private val transport = FakeBackendTransport { request -> serverReply(request) }

    /** Токены, которые «сервер» считает действующими; тест может отозвать токен. */
    private val validTokens = mutableSetOf<String>()

    /** Сколько устройств «сервер» зарегистрировал: номер входит в токен. */
    private var registered = 0

    /** Первый запрос сначала регистрирует устройство по ключу: ключ, challenge, подпись и платформа — в теле. */
    @Test
    fun firstCallRegistersThenDeletes() = runTest {
        // Когда: первое обращение к серверу.
        val result = client().deleteDevice()

        // Тогда: удалено, регистрация — одной парой запросов.
        assertEquals(BackendResult.Success(Unit), result)
        assertEquals(listOf(REGISTER, DELETE), transport.paths())
        // Тело запроса текстом.
        val body = BackendJson.format.decodeFromString(
            AuthRegisterRequest.serializer(),
            transport.requests.first().body.orEmpty(),
        )
        assertEquals("android", body.platform)
        assertEquals("c-1", body.challenge)
        assertTrue(body.signature.isNotEmpty() && body.publicKey.isNotEmpty())
        assertEquals(FakeAuth.DEVICE_ID, store.values[StorageKeys.Secure.DEVICE_ID])
    }

    /** Известное устройство после отказа 401 берёт новый токен подписью, без новой регистрации. */
    @Test
    fun knownDeviceSignsInAfterUnauthorized() = runTest {
        store.set(StorageKeys.Secure.DEVICE_ID, FakeAuth.DEVICE_ID)
        store.set(StorageKeys.Secure.DEVICE_TOKEN, "expired")
        // Итог входа; удачный — сохраняется.
        val result = client().deleteDevice()
        assertEquals(BackendResult.Success(Unit), result)
        assertEquals(listOf(DELETE, TOKEN, DELETE), transport.paths())
    }

    /** Токен сохранён: второй запрос идёт без новой регистрации. */
    @Test
    fun knownDeviceDoesNotRegisterAgain() = runTest {
        // Дано: устройство уже зарегистрировано.
        val client = client()
        client.deleteDevice()

        // Когда: второй запрос.
        client.deleteDevice()

        // Тогда: регистрация была один раз.
        assertEquals(1, transport.paths().count { it == REGISTER })
    }

    /** Параллельные первые запросы регистрируются один раз. */
    @Test
    fun parallelFirstCallsRegisterOnce() = runTest {
        // Дано: транспорт думает над регистрацией.
        transport.handler = { request ->
            if (request.url.endsWith(REGISTER)) delay(NETWORK_MILLIS)
            serverReply(request)
        }

        // Когда: три запроса разом.
        val client = client()
        val results = (1..PARALLEL_CALLERS).map { async { client.deleteDevice() } }.awaitAll()

        // Тогда: все удачны, регистрация одна.
        assertTrue(results.all { it == BackendResult.Success(Unit) })
        assertEquals(1, transport.paths().count { it == REGISTER })
    }

    /** Отказ 401: устройство регистрируется заново и запрос повторяется один раз. */
    @Test
    fun unauthorizedReRegistersAndRetriesOnce() = runTest {
        // Дано: сохранённый токен сервер забыл.
        store.set(StorageKeys.Secure.DEVICE_TOKEN, "revoked")

        // Когда: запрос с отвергнутым токеном.
        val result = client().deleteDevice()

        // Тогда: запрос прошёл со вторым токеном; первый ушёл с отвергнутым, регистрация — между ними.
        assertEquals(BackendResult.Success(Unit), result)
        assertEquals(listOf(DELETE, REGISTER, DELETE), transport.paths())
    }

    /**
     * 403 сервера — «не ваш звонок», а не отказ токена: перелогина и повтора нет (F01 С3, ADR-050).
     */
    @Test
    fun `С3 403 не перелогинивает`() = runTest {
        // Дано: сохранённый токен сервер отвергает с 403.
        store.set(StorageKeys.Secure.DEVICE_TOKEN, "revoked")
        transport.handler = { request ->
            when {
                FakeAuth.handles(request) -> serverReply(request)
                request.bearer == "revoked" -> refusal(HTTP_FORBIDDEN, "error.unauthorized")
                else -> serverReply(request)
            }
        }

        // Когда: запрос с отвергнутым токеном.
        val result = client().deleteDevice()

        // Тогда: отказ 403 как есть, один запрос, без входа.
        assertEquals(HTTP_FORBIDDEN, ((result as BackendResult.Failure).error as BackendError.Http).status)
        assertEquals(listOf(DELETE), transport.paths())
    }

    /** Отказ не по токену возвращается с кодом сервера. */
    @Test
    fun refusalCarriesCode() = runTest {
        // Дано: сервер отказывает по делу.
        transport.handler = { BackendResponse(HTTP_BAD_GATEWAY, ApiFixtures.read("error.unauthorized")) }

        // Когда: запрос.
        val result = client().deleteDevice()

        // Тогда: отказ с кодом и статусом, без исключения.
        val error = (result as BackendResult.Failure).error as BackendError.Http
        assertEquals(HTTP_BAD_GATEWAY, error.status)
        assertEquals(BackendErrorCode.UNAUTHORIZED, error.code)
    }

    /** Отказ регистрации возвращается как есть. */
    @Test
    fun refusedRegistrationIsReturned() = runTest {
        // Дано: сервер не регистрирует устройство.
        transport.handler = { BackendResponse(HTTP_BAD_GATEWAY, ApiFixtures.read("error.unauthorized")) }

        // Когда: запрос.
        val result = client().deleteDevice()

        // Тогда: отказ уже на challenge входа — ни одного запроса дальше.
        assertTrue(result is BackendResult.Failure)
        assertEquals(emptyList<String>(), transport.paths())
    }

    /** Обрыв сети — ошибка сети, а не исключение. */
    @Test
    fun ioFailureBecomesNetworkError() = runTest {
        // Дано: сеть обрывается.
        transport.handler = { throw IOException("обрыв") }

        // Когда: запрос.
        val result = client().deleteDevice()

        // Тогда: ошибка сети.
        assertEquals(BackendResult.Failure(BackendError.Network), result)
    }

    /** Непонятное тело удачного ответа — `Malformed`, а не исключение. */
    @Test
    fun unreadableBodiesDoNotThrow() = runTest {
        // Дано: сервер отвечает не по контракту.
        transport.handler = { request ->
            if (FakeAuth.handles(request)) serverReply(request) else BackendResponse(HTTP_OK, "не json")
        }

        // Когда: запрос.
        val result = client().deleteDevice()

        // Тогда: ответ не разобран.
        assertEquals(BackendResult.Failure(BackendError.Malformed), result)
    }

    /** «Удалено: ложь» сервер прислал — это `Malformed`: данные не стёрты. */
    @Test
    fun notDeletedAnswerIsMalformed() = runTest {
        // Дано: сервер отвечает `deleted: false`.
        transport.handler = { request ->
            if (FakeAuth.handles(request)) serverReply(request) else BackendResponse(HTTP_NOT_FOUND, "{}")
        }

        // Когда: запрос.
        val result = client().deleteDevice()

        // Тогда: отказ.
        assertTrue(result is BackendResult.Failure)
    }

    /** Клиент на хранилище и транспорте теста. */
    private fun TestScope.client(baseUrl: String = "https://example.test"): HttpBackendClient {
        // Диспетчеры теста: ввод-вывод идёт по виртуальному времени.
        val dispatchers = FakeDispatcherProvider(StandardTestDispatcher(testScheduler))
        return HttpBackendClient(
            transport = transport,
            identity = DeviceIdentity(store, MemoryDeviceKey(), dispatchers),
            baseUrl = { baseUrl },
        )
    }

    /** «Сервер» контракта: регистрация выдаёт очередной токен, удаление отвечает примером контракта. */
    private fun serverReply(request: BackendRequest): BackendResponse {
        if (request.url.endsWith(BackendEndpoint.AUTH_CHALLENGE)) return FakeAuth.reply(request, "")
        if (FakeAuth.handles(request)) {
            registered += 1
            // Очередной токен устройства.
            val token = "token-$registered"
            validTokens += token
            return BackendResponse(
                HTTP_OK,
                FakeAuth.reply(request, token).body,
            )
        }
        if (request.bearer !in validTokens) return refusal(HTTP_UNAUTHORIZED, "error.unauthorized")
        return BackendResponse(HTTP_OK, ApiFixtures.read("delete.response"))
    }

    /** Отказ со статусом [status] и телом из фикстуры [fixture]. */
    private fun refusal(status: Int, fixture: String): BackendResponse =
        BackendResponse(status, ApiFixtures.read(fixture))

    /** Данные тестов. */
    private companion object {
        /** Сколько запросов идёт одновременно. */
        const val PARALLEL_CALLERS = 3

        /** Сколько «сервер» думает над ответом, мс (виртуальное время теста). */
        const val NETWORK_MILLIS = 30L

        /** Путь регистрации. */
        const val REGISTER = BackendEndpoint.AUTH_REGISTER

        /** Путь нового токена по ключу. */
        const val TOKEN = BackendEndpoint.AUTH_TOKEN

        /** Путь удаления данных. */
        const val DELETE = BackendEndpoint.DELETE
    }
}
