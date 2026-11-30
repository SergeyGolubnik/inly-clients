/*
 * HttpAttachmentsBackendTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет маршруты вложений: создание загрузки, части сырыми байтами (тип содержимого и порядок),
 * скачивание файла и подтверждение «сохранил» (404 — не ошибка).
 * Зачем: часть уходит байтами, а не JSON, а файл приходит байтами, а не текстом: ошибка здесь портит файл (ERR-0265
 * iOS: «Файл недоступен»).
 * Связи: проверяет HttpAttachmentsBackend и OkHttp-кодирование через BackendRequest.rawBody.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendRequest
import chat.inly.messenger.services.backend.BackendResponse
import chat.inly.messenger.services.backend.BackendResult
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
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.util.Base64

/** Тесты маршрутов вложений. */
class HttpAttachmentsBackendTest {
    /** Хранилище секретов в памяти. */
    private val store = InMemorySecureStore()

    /** Ответ сервера на маршрут вложений; тест может заменить. */
    private var reply: (BackendRequest) -> BackendResponse = { BackendResponse(HTTP_OK, "{}") }

    /** Транспорт: регистрация выдаёт токен, остальное — ответ теста. */
    private val transport = FakeBackendTransport { request ->
        if (FakeAuth.handles(request)) {
            FakeAuth.reply(request, DEVICE_TOKEN)
        } else {
            reply(request)
        }
    }

    /** Создание загрузки: свойства файла уходят по контракту, в ответе id и размер части. */
    @Test
    fun createSendsFileProperties() = runTest {
        // Дано: сервер выдаёт место под файл.
        reply = { BackendResponse(HTTP_OK, """{"id":"A1B2","part_bytes":786432}""") }
        // Фото 1024 × 768.
        val photo = ChatAttachment(AttachmentKind.IMAGE, "image/jpeg", size = 2_048, width = 1_024, height = 768)

        // Когда: создана загрузка для контакта.
        val result = backend().create(AttachmentUpload("k1", photo))

        // Тогда: POST с видом, типом, размером и кадром; id в нижнем регистре, часть 768 КБ.
        val request = transport.requests.last()
        assertTrue(request.url.endsWith(BackendEndpoint.MESSAGE_ATTACHMENTS))
        assertEquals(
            """{"contact_id":"k1","kind":"image","mime":"image/jpeg","size":2048,"width":1024,"height":768}""",
            request.body,
        )
        // Место на сервере.
        val slot = (result as BackendResult.Success).value
        assertEquals("a1b2", slot.id)
        assertEquals(PART_BYTES, slot.partBytes)
    }

    /** Часть уходит сырыми байтами (PUT, base64 для транспорта, флаг rawBody), ответ — «готово целиком». */
    @Test
    fun partIsSentAsRawBytes() = runTest {
        // Дано: сервер принял последнюю часть.
        reply = { BackendResponse(HTTP_OK, """{"received":7,"complete":true}""") }
        // Часть файла.
        val bytes = byteArrayOf(1, 2, 3, -1, 0, 127)

        // Когда: отправлена часть номер 2.
        val result = backend().uploadPart("a1b2", index = 2, bytes = bytes)

        // Тогда: PUT …/parts/2, тело — base64 тех же байт, флаг сырого тела, файл загружен целиком.
        val request = transport.requests.last()
        assertEquals("PUT", request.method)
        assertTrue(request.url.endsWith("v1/messages/attachments/a1b2/parts/2"))
        assertTrue(request.rawBody)
        assertArrayEquals(bytes, Base64.getDecoder().decode(checkNotNull(request.body)))
        assertEquals(true, (result as BackendResult.Success).value)
    }

    /** Скачивание возвращает байты файла без искажений. */
    @Test
    fun downloadReturnsExactBytes() = runTest {
        // Дано: транспорт отдаёт файл в base64 (как для бинарного ответа).
        val file = ByteArray(BINARY_SIZE) { index -> (index * 31).toByte() }
        reply = { BackendResponse(HTTP_OK, Base64.getEncoder().encodeToString(file)) }

        // Когда: файл скачан.
        val result = backend().download("a1b2")

        // Тогда: GET с запросом бинарного ответа и те же байты.
        val request = transport.requests.last()
        assertEquals("GET", request.method)
        assertTrue(request.binary)
        assertArrayEquals(file, (result as BackendResult.Success).value)
    }

    /** «Сохранил»: успех и 404 — успех (файл уже стёрт), прочие отказы возвращаются. */
    @Test
    fun confirmTreatsMissingFileAsDone() = runTest {
        // Дано: файл на сервере уже стёрт.
        reply = { BackendResponse(HTTP_NOT_FOUND, """{"code":"not_found","error":"x"}""") }

        // Когда: подтверждено.
        val missing = backend().confirm("a1b2")

        // Тогда: DELETE и успех.
        assertEquals("DELETE", transport.requests.last().method)
        assertTrue(missing is BackendResult.Success)

        // Когда: сервер упал.
        reply = { BackendResponse(SERVER_ERROR, "{}") }
        // Итог подтверждения при отказе.
        val failed = backend().confirm("a1b2")

        // Тогда: отказ сохранён.
        assertFalse(failed is BackendResult.Success)
        assertEquals(SERVER_ERROR, ((failed as BackendResult.Failure).error as BackendError.Http).status)
    }

    /** Запросы с токеном устройства на хранилище и транспорте теста. */
    private fun TestScope.gateway(): AuthorizedGateway = HttpBackendClient(
        transport = transport,
        identity = DeviceIdentity(
            store,
            MemoryDeviceKey(),
            FakeDispatcherProvider(StandardTestDispatcher(testScheduler)),
        ),
        baseUrl = { "https://example.test" },
    ).gateway

    /** Маршруты вложений. */
    private fun TestScope.backend(): HttpAttachmentsBackend = HttpAttachmentsBackend(gateway())

    /** Значения тестов. */
    private companion object {
        /** Токен устройства, который выдаёт «сервер». */
        const val DEVICE_TOKEN = "token-1"

        /** Размер части от сервера: 768 КБ. */
        const val PART_BYTES = 786_432

        /** Размер «файла» для скачивания. */
        const val BINARY_SIZE = 4_096

        /** Ответ 500. */
        const val SERVER_ERROR = 500
    }
}
