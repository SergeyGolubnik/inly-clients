/*
 * HttpBackendClientPushTest.kt
 * Inly Android · Services · Тесты · Клиент сервера
 *
 * Что делает: проверяет запросы пушей клиента сервера на фейковом транспорте: профиль уходит с токеном устройства
 * (после регистрации), тело — как в контракте, отказ — ошибка.
 * Зачем: сервер пушей — тот же клиент, что кошелёк (PushBackend); путь, метод и токен должны совпадать с контрактом.
 * Связи: проверяет HttpBackendClient как PushBackend с DeviceIdentity, InMemorySecureStore и FakeBackendTransport;
 * ответы — фикстуры контракта (ApiFixtures).
 */

package chat.inly.messenger.services.backend

import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.PushRegisterRequest
import chat.inly.messenger.services.testing.FakeDispatcherProvider
import chat.inly.messenger.services.testing.InMemorySecureStore
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_OK

/** Тесты запросов пушей клиента сервера. */
class HttpBackendClientPushTest {
    /** Секретное хранилище в памяти. */
    private val store = InMemorySecureStore()

    /** Транспорт: отвечает как сервер контракта, профиль — тем, что задал тест. */
    private val transport = FakeBackendTransport { request -> serverReply(request) }

    /** Ответ сервера на профиль; тест может задать отказ. */
    private var registerReply = BackendResponse(HTTP_OK, ApiFixtures.read("push.register.response"))

    /** Профиль уходит после регистрации устройства, с его токеном, телом из контракта. */
    @Test
    fun registerPushSendsProfileWithDeviceToken() = runTest {
        // Дано: профиль из примера контракта.
        val profile = BackendJson.format.decodeFromString(
            PushRegisterRequest.serializer(),
            ApiFixtures.read("push.register.request.android"),
        )

        // Когда: профиль отправлен с нового устройства.
        val result = client().registerPush(profile)

        // Тогда: регистрация, затем профиль методом POST с токеном устройства и тем же телом.
        assertEquals(BackendResult.Success(Unit), result)
        assertEquals(listOf(BackendEndpoint.AUTH_REGISTER, BackendEndpoint.PUSH_REGISTER), transport.paths())
        assertEquals("POST", transport.requests[1].method)
        assertEquals(DEVICE_TOKEN, transport.requests[1].bearer)
        // Тело профиля, как его получил сервер.
        val sent = BackendJson.format.decodeFromString(
            PushRegisterRequest.serializer(),
            checkNotNull(transport.requests[1].body),
        )
        assertEquals(profile, sent)
    }

    /** Отказ сервера (неверный адрес FCM) — ошибка с кодом, а не исключение. */
    @Test
    fun refusalIsFailure() = runTest {
        // Дано: сервер отказывает профилю.
        registerReply = BackendResponse(HTTP_BAD_REQUEST, """{"code":"bad_request","error":"token"}""")

        // Когда: профиль отправлен.
        val result = client().registerPush(
            BackendJson.format.decodeFromString(
                PushRegisterRequest.serializer(),
                ApiFixtures.read("push.register.request.android"),
            ),
        )

        // Тогда: отказ 400 с кодом контракта.
        assertTrue(result is BackendResult.Failure)
        assertEquals(HTTP_BAD_REQUEST, ((result as BackendResult.Failure).error as BackendError.Http).status)
    }

    /** Клиент на хранилище и транспорте теста. */
    private fun TestScope.client(): HttpBackendClient = HttpBackendClient(
        transport = transport,
        identity = DeviceIdentity(
            store,
            MemoryDeviceKey(),
            FakeDispatcherProvider(StandardTestDispatcher(testScheduler)),
        ),
        baseUrl = { "https://example.test" },
    )

    /** «Сервер» контракта: регистрация выдаёт токен, профиль отвечает примером контракта. */
    private fun serverReply(request: BackendRequest): BackendResponse = when {
        FakeAuth.handles(request) -> FakeAuth.reply(request, DEVICE_TOKEN)
        request.url.endsWith(BackendEndpoint.PUSH_REGISTER) -> registerReply
        else -> BackendResponse(HTTP_BAD_REQUEST, "{}")
    }

    /** Значения тестов. */
    private companion object {
        /** Токен устройства, который выдаёт «сервер». */
        const val DEVICE_TOKEN = "token-1"
    }
}
