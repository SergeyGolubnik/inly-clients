/*
 * HttpMessagePrivacyTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет приватность сообщений: `GET` читает значения, `PATCH` шлёт только заданные поля, отказ сервера
 * даёт `null`.
 * Зачем: «Прочитано» и «Был в сети» взаимны; лишнее поле в теле выключило бы то, что человек не трогал.
 * Связи: проверяет HttpMessagePrivacy и MessagePrivacyDto с FakeBackendTransport.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendRequest
import chat.inly.messenger.services.backend.BackendResponse
import chat.inly.messenger.services.backend.DeviceIdentity
import chat.inly.messenger.services.backend.FakeAuth
import chat.inly.messenger.services.backend.FakeBackendTransport
import chat.inly.messenger.services.backend.HttpBackendClient
import chat.inly.messenger.services.backend.MemoryDeviceKey
import chat.inly.messenger.services.testing.FakeDispatcherProvider
import chat.inly.messenger.services.testing.InMemorySecureStore
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
import java.net.HttpURLConnection.HTTP_OK

/** Тесты приватности сообщений. */
class HttpMessagePrivacyTest {
    /** Хранилище секретов в памяти. */
    private val store = InMemorySecureStore()

    /** Ответ сервера на маршрут приватности; тест может заменить. */
    private var reply: (BackendRequest) -> BackendResponse = { BackendResponse(HTTP_OK, "{}") }

    /** Транспорт: регистрация выдаёт токен, остальное — ответ теста. */
    private val transport = FakeBackendTransport { request ->
        if (FakeAuth.handles(request)) {
            FakeAuth.reply(request, "token-1")
        } else {
            reply(request)
        }
    }

    /** Чтение: значения берутся из `settings`. */
    @Test
    fun loadReadsSettings() = runTest {
        // Дано: сервер отвечает значениями, где «Был в сети» выключено.
        reply = { BackendResponse(HTTP_OK, """{"settings":{"read_receipts":true,"last_seen":false}}""") }

        // Когда: значения прочитаны.
        val privacy = HttpMessagePrivacy(gateway()).load()

        // Тогда: GET на маршрут настроек; значения как у сервера.
        val request = transport.requests.last()
        assertEquals("GET", request.method)
        assertTrue(request.url.endsWith(BackendEndpoint.MESSAGES_SETTINGS))
        assertEquals(MessagePrivacy(readReceipts = true, lastSeen = false), privacy)
    }

    /** Изменение: в теле только заданное поле, итог — ответ сервера. */
    @Test
    fun updateSendsOnlyChangedField() = runTest {
        // Дано: сервер подтверждает выключенное «Прочитано».
        reply = { BackendResponse(HTTP_OK, """{"settings":{"read_receipts":false,"last_seen":true}}""") }

        // Когда: выключено «Прочитано».
        val privacy = HttpMessagePrivacy(gateway()).update(readReceipts = false)

        // Тогда: PATCH с одним полем, без `last_seen`.
        val request = transport.requests.last()
        assertEquals("PATCH", request.method)
        assertEquals("""{"read_receipts":false}""", request.body)
        assertEquals(MessagePrivacy(readReceipts = false, lastSeen = true), privacy)
    }

    /** Отказ сервера: значений нет. */
    @Test
    fun failureGivesNull() = runTest {
        // Дано: сервер отвечает ошибкой.
        reply = { BackendResponse(HTTP_INTERNAL_ERROR, "{}") }

        // Когда: значения читаются и меняются.
        val service = HttpMessagePrivacy(gateway())

        // Тогда: оба вызова дают `null`.
        assertNull(service.load())
        assertNull(service.update(lastSeen = false))
    }

    /** Клиент сервера для теста. */
    private fun TestScope.gateway(): AuthorizedGateway = HttpBackendClient(
        transport = transport,
        identity = DeviceIdentity(
            store,
            MemoryDeviceKey(),
            FakeDispatcherProvider(StandardTestDispatcher(testScheduler)),
        ),
        baseUrl = { "https://example.test" },
    ).gateway
}
