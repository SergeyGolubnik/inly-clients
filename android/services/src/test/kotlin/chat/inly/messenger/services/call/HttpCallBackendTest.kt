/*
 * HttpCallBackendTest.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: проверяет маршруты звонков на фейковом транспорте: тело `POST /v1/calls` для контакта и для ссылки по
 * примерам контракта, разбор билета, повтор создания тем же `client_id` при потерянном ответе (ERR-0218), ответ,
 * отбой, состояние, «Перезвонить мне», блок гостя, отказы с `retry_after_s`.
 * Зачем: пути и поля должны совпадать с GlassesVoice `backend/API.md` байт в байт.
 * Связи: проверяет HttpCallBackend поверх HttpBackendClient, DeviceIdentity, InMemorySecureStore; CallFailureMapping.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallFailure
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.services.backend.ApiFixtures
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendRequest
import chat.inly.messenger.services.backend.BackendResponse
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.DeviceIdentity
import chat.inly.messenger.services.backend.FakeAuth
import chat.inly.messenger.services.backend.FakeBackendTransport
import chat.inly.messenger.services.backend.HttpBackendClient
import chat.inly.messenger.services.backend.MemoryDeviceKey
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.CallCreateBody
import chat.inly.messenger.services.testing.FakeDispatcherProvider
import chat.inly.messenger.services.testing.InMemorySecureStore
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAVAILABLE

/** Тесты маршрутов звонков. */
class HttpCallBackendTest {
    /** Хранилище секретов в памяти. */
    private val store = InMemorySecureStore()

    /** Ответ сервера на маршрут звонков; тест может заменить. */
    private var reply: suspend (BackendRequest) -> BackendResponse = { BackendResponse(HTTP_OK, "{}") }

    /** Транспорт: регистрация выдаёт токен, остальное — ответ теста. */
    private val transport = FakeBackendTransport { request ->
        if (FakeAuth.handles(request)) {
            FakeAuth.reply(request, DEVICE_TOKEN)
        } else {
            reply(request)
        }
    }

    /** Звонок по ссылке: тело как в примере контракта, билет — со ссылкой и кодом. */
    @Test
    fun linkCallSendsContractBodyAndParsesTicket() = runTest {
        // Дано: сервер отвечает примером билета ссылки.
        reply = { BackendResponse(HTTP_OK, ApiFixtures.read("calls.response.link")) }
        // Заявка как в примере контракта.
        val request = CallRequest(
            target = CallTarget.Link(),
            clientId = "2f6d8a10-4b3c-4e5f-9a1b-2c3d4e5f6a7b",
            label = "Аня",
            previewName = true,
        )

        // Когда: создан звонок.
        val result = backend().create(request)

        // Тогда: тело совпадает с примером, билет — как в нём.
        val sent = transport.requests.last()
        assertEquals("POST", sent.method)
        assertEquals(DEVICE_TOKEN, sent.bearer)
        assertTrue(sent.url.endsWith("v1/calls"))
        assertEquals(
            BackendJson.format.decodeFromString(CallCreateBody.serializer(), ApiFixtures.read("calls.request.link")),
            BackendJson.format.decodeFromString(CallCreateBody.serializer(), checkNotNull(sent.body)),
        )
        // В теле только адресат, имя и вид звонка.
        assertEquals(
            setOf("client_id", "to", "label", "preview_name", "kind"),
            Json.parseToJsonElement(checkNotNull(sent.body)).jsonObject.keys,
        )
        // Билет из ответа.
        val ticket = (result as BackendResult.Success).value
        assertEquals("0b8f3c1a-2d4e-4f60-9a7b-8c9d0e1f2a3b", ticket.callId)
        assertEquals("wss://inly.chat/v1/calls/0b8f3c1a-2d4e-4f60-9a7b-8c9d0e1f2a3b/ws", ticket.relayUrl)
        assertEquals("https://inly.chat/c/7K2M9QXA", ticket.link)
        assertEquals("7K2M9QXA", ticket.code)
        assertEquals(3300, ticket.maxSeconds)
    }

    /** Звонок контакту: `to.contact_id`, без `preview_name` и языков. */
    @Test
    fun contactCallBodyMatchesContractExample() = runTest {
        // Дано: ответ — билет.
        reply = { BackendResponse(HTTP_OK, ApiFixtures.read("calls.response.link")) }
        // Заявка контакту как в примере.
        val request = CallRequest(
            target = CallTarget.Contact("5f0c1d2e-3a4b-4c5d-8e6f-7a8b9c0d1e2f"),
            clientId = "3a7e9b21-5c4d-4f60-8b2c-3d4e5f6a7b8c",
        )

        // Когда: создан звонок.
        backend().create(request)

        // Тогда: тело — как в примере контракта.
        assertEquals(
            BackendJson.format.decodeFromString(CallCreateBody.serializer(), ApiFixtures.read("calls.request.contact")),
            BackendJson.format.decodeFromString(
                CallCreateBody.serializer(),
                checkNotNull(transport.requests.last().body),
            ),
        )
        assertTrue("preview_name" !in checkNotNull(transport.requests.last().body))
    }

    /** Потерян ответ сети — тот же запрос повторяется один раз с тем же client_id (ERR-0218 iOS). */
    @Test
    fun createRetriesOnceWithSameClientIdAfterLostReply() = runTest {
        // Дано: первый ответ потерян, второй пришёл.
        var attempts = 0
        reply = {
            attempts += 1
            if (attempts == 1) throw IOException("reset")
            BackendResponse(HTTP_OK, ApiFixtures.read("calls.response.link"))
        }

        // Когда: создан звонок.
        val result = backend().create(CallRequest(CallTarget.Link(), clientId = "same-id"))

        // Тогда: два запроса с одним client_id, звонок создан.
        val bodies = transport.requests.filter { it.url.endsWith("v1/calls") }.map { it.body }
        assertEquals(2, bodies.size)
        assertEquals(bodies[0], bodies[1])
        assertTrue("same-id" in checkNotNull(bodies[0]))
        assertTrue(result is BackendResult.Success)
    }

    /** Тело 2xx, которое не разобрать, тоже повторяется один раз; потом — отказ «bad_response». */
    @Test
    fun malformedSuccessIsRetriedOnceThenFails() = runTest {
        // Дано: сервер отвечает 200 без билета.
        reply = { BackendResponse(HTTP_OK, "{}") }

        // Когда: создан звонок.
        val result = backend().create(CallRequest(CallTarget.Link(), clientId = "c"))

        // Тогда: два запроса, итог — Malformed → отказ bad_response.
        assertEquals(2, transport.requests.count { it.url.endsWith("v1/calls") })
        // Ошибка итога.
        val error = (result as BackendResult.Failure).error
        assertEquals(BackendError.Malformed, error)
        assertEquals(CallFailure.Server("bad_response", HTTP_OK), error.toCallFailure())
    }

    /** Отказы сервера не повторяются и становятся отказами с понятной причиной. */
    @Test
    fun refusalsAreNotRetriedAndMapToFailures() = runTest {
        // Дано: сервер занят, с паузой повтора.
        reply = { BackendResponse(429, """{"code":"server_busy","error":"x","retry_after_s":30}""") }

        // Когда: создан звонок.
        val busy = backend().create(CallRequest(CallTarget.Link(), clientId = "c"))

        // Тогда: один запрос, отказ с паузой 30 с.
        assertEquals(1, transport.requests.count { it.url.endsWith("v1/calls") })
        assertEquals(CallFailure.ServerBusy(30), (busy as BackendResult.Failure).error.toCallFailure())

        // Дано: собеседник недостижим.
        reply = { BackendResponse(HTTP_CONFLICT, """{"code":"callee_unreachable","error":"x"}""") }
        // Тогда: отказ «недостижим».
        val unreachable = backend().create(CallRequest(CallTarget.Contact("c"), clientId = "c2"))
        assertEquals(CallFailure.Unreachable, (unreachable as BackendResult.Failure).error.toCallFailure())
    }

    /** Ответ на звонок: POST /answer, адрес реле из ответа. */
    @Test
    fun answerReturnsRelayUrl() = runTest {
        // Дано: сервер отвечает адресом реле.
        reply = { BackendResponse(HTTP_OK, """{"ws_url":"wss://inly.chat/v1/calls/abc/ws","state":"active"}""") }

        // Когда: ответили.
        val result = backend().answer("abc")

        // Тогда: POST /v1/calls/abc/answer и адрес реле.
        assertTrue(transport.requests.last().url.endsWith("v1/calls/abc/answer"))
        assertEquals("wss://inly.chat/v1/calls/abc/ws", (result as BackendResult.Success).value)
    }

    /** Отбой, отклонение, блок гостя — на свои маршруты. */
    @Test
    fun hangupDeclineAndBlockUseTheirRoutes() = runTest {
        // Когда: отбой, отклонение и блок.
        val backend = backend()
        backend.hangup("abc")
        backend.decline("abc")
        backend.blockPeer("abc")

        // Тогда: три POST на свои маршруты.
        val paths = transport.paths().filter { it.contains("calls") }
        assertEquals(listOf("v1/calls/abc/hangup", "v1/calls/abc/decline", "v1/calls/abc/block"), paths)
    }

    /** Состояние звонка разбирается из примера контракта. */
    @Test
    fun stateParsesFixture() = runTest {
        // Дано: сервер отвечает примером состояния.
        reply = { BackendResponse(HTTP_OK, ApiFixtures.read("calls.state.response")) }

        // Когда: спросили состояние.
        val state = (backend().state("abc") as BackendResult.Success).value

        // Тогда: GET, звонок закончен звонящим.
        assertEquals("GET", transport.requests.last().method)
        assertTrue(state.isOver)
    }

    /** Звонков на этом хосте нет (404 без кода) — «Общение» выключено; 503 calls_off — тоже. */
    @Test
    fun missingRouteAndCallsOffMapToCallsOff() = runTest {
        // Дано: старый хост отвечает 404 без кода.
        reply = { BackendResponse(HTTP_NOT_FOUND, "Not found") }
        // Когда: создан звонок.
        val missing = backend().create(CallRequest(CallTarget.Link(), clientId = "c"))
        // Тогда: «звонки выключены».
        assertEquals(CallFailure.CallsOff, (missing as BackendResult.Failure).error.toCallFailure())

        // Дано: сервер явно выключил звонки.
        reply = { BackendResponse(HTTP_UNAVAILABLE, """{"code":"calls_off","error":"x"}""") }
        // Тогда: тоже «звонки выключены».
        val off = backend().create(CallRequest(CallTarget.Link(), clientId = "c2"))
        assertEquals(CallFailure.CallsOff, (off as BackendResult.Failure).error.toCallFailure())
    }

    /** Токен реле — токен устройства (регистрация, если токена ещё нет). */
    @Test
    fun relayTokenIsDeviceToken() = runTest {
        // Когда: запрошен токен реле.
        val token = (backend().relayToken() as BackendResult.Success).value

        // Тогда: токен, который выдала регистрация; повтор токена не меняет.
        assertEquals(DEVICE_TOKEN, token)
        assertNull(transport.requests.firstOrNull { it.bearer != null && it.url.endsWith("calls") })
    }

    /** Маршруты звонков на хранилище и транспорте теста. */
    private fun TestScope.backend(): HttpCallBackend {
        // Клиент сервера с настоящей идентичностью устройства.
        val client = HttpBackendClient(
            transport = transport,
            identity = DeviceIdentity(
                store,
                MemoryDeviceKey(),
                FakeDispatcherProvider(StandardTestDispatcher(testScheduler)),
            ),
            baseUrl = { "https://example.test" },
        )
        return HttpCallBackend(client.gateway, client.relayToken)
    }

    /** Значения тестов. */
    private companion object {
        /** Токен устройства, который выдаёт «сервер». */
        const val DEVICE_TOKEN = "token-1"
    }
}
