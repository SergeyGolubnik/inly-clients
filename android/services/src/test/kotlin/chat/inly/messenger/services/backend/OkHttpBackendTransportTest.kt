/*
 * OkHttpBackendTransportTest.kt
 * Inly Android · Services · Тесты · Транспорт сервера
 *
 * Что делает: проверяет боевой транспорт на настоящем HTTP: маленький сервер на локальном сокете записывает
 * запрос OkHttp и отвечает заданным статусом и телом.
 * Зачем: на эмуляторе транспорт подменяет заглушка, в остальных тестах — фейк; без этого теста боевой класс
 * впервые выполнился бы при регистрации на телефоне владельца. Проверяется то, что видит сервер: метод, путь,
 * заголовок авторизации, тип и тело запроса — и то, что получает клиент: статус, тело в UTF-8, ошибки
 * ввода-вывода.
 * Связи: проверяет OkHttpBackendTransport; сервер теста — java.net.ServerSocket, без сторонних библиотек.
 */

package chat.inly.messenger.services.backend

import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

/** Тесты боевого транспорта на локальном HTTP-сервере. */
class OkHttpBackendTransportTest {
    /** Сокет сервера теста на свободном порту локального адреса. */
    private val serverSocket = ServerSocket(0, 1, InetAddress.getLoopbackAddress())

    /** Поток сервера теста: принимает соединение, пока тест ждёт ответ. */
    private val executor = Executors.newSingleThreadExecutor()

    /** Транспорт под проверкой. */
    private val transport = OkHttpBackendTransport()

    /** Адрес сервера теста. */
    private val baseUrl = "http://127.0.0.1:${serverSocket.localPort}"

    /** Закрывает сервер теста. */
    @After
    fun tearDown() {
        serverSocket.close()
        executor.shutdownNow()
    }

    /** POST с токеном и телом: сервер видит метод, путь, заголовок авторизации, тип JSON и тело в UTF-8. */
    @Test
    fun postCarriesBearerAndJsonBody() = runTest {
        // Дано: сервер ответит успехом.
        val served = serveOnce(status = "200 OK", body = """{"ok":true}""")

        // Когда: отправлен запрос с токеном и телом, в котором есть не-ASCII символы.
        val response = transport.execute(
            BackendRequest(method = "POST", url = "$baseUrl/v1/register", bearer = "device.token", body = REQUEST_BODY),
        )

        // Тогда: сервер получил ровно этот запрос, клиент — статус и тело.
        val request = served.get(WAIT_SECONDS, TimeUnit.SECONDS)
        assertEquals("POST /v1/register HTTP/1.1", request.line)
        assertEquals("Bearer device.token", request.headers["authorization"])
        assertEquals("application/json; charset=utf-8", request.headers["content-type"])
        assertEquals(REQUEST_BODY, request.body)
        assertEquals(BackendResponse(HTTP_OK, """{"ok":true}"""), response)
    }

    /** GET без токена и тела; отказ сервера — это ответ со статусом и русским текстом, а не исключение. */
    @Test
    fun getWithoutBearerReturnsRefusalAsResponse() = runTest {
        // Дано: сервер откажет с телом по контракту.
        val served = serveOnce(status = "401 Unauthorized", body = ApiFixtures.read("error.unauthorized").trim())

        // Когда: отправлен запрос без авторизации.
        val response = transport.execute(BackendRequest(method = "GET", url = "$baseUrl/v1/balance"))

        // Тогда: заголовка авторизации и тела в запросе нет; отказ пришёл как ответ, кириллица цела.
        val request = served.get(WAIT_SECONDS, TimeUnit.SECONDS)
        assertEquals("GET /v1/balance HTTP/1.1", request.line)
        assertFalse(request.headers.containsKey("authorization"))
        assertEquals("", request.body)
        assertEquals(BackendResponse(HTTP_UNAUTHORIZED, ApiFixtures.read("error.unauthorized").trim()), response)
    }

    /** POST без тела уходит с пустым телом: сервер читает `{}` по умолчанию (маршрут «Удалить мои данные»). */
    @Test
    fun postWithoutBodySendsEmptyBody() = runTest {
        // Дано: сервер ответит успехом.
        val served = serveOnce(status = "200 OK", body = """{"deleted":true}""")

        // Когда: отправлен POST без тела.
        transport.execute(BackendRequest(method = "POST", url = "$baseUrl/v1/delete", bearer = "device.token"))

        // Тогда: запрос дошёл, тело пустое.
        val request = served.get(WAIT_SECONDS, TimeUnit.SECONDS)
        assertEquals("POST /v1/delete HTTP/1.1", request.line)
        assertEquals("", request.body)
    }

    /** Сервер недоступен — исключение ввода-вывода: клиент превратит его в ошибку сети. */
    @Test
    fun refusedConnectionThrowsIoException() = runTest {
        // Дано: на порту никто не слушает.
        serverSocket.close()

        // Когда и тогда: запрос падает ошибкой ввода-вывода.
        assertThrowsIo { transport.execute(BackendRequest(method = "GET", url = "$baseUrl/v1/balance")) }
    }

    /** Неверный адрес сервера (опечатка разработчика в настройках) — тоже ошибка ввода-вывода, а не падение. */
    @Test
    fun malformedUrlThrowsIoException() = runTest {
        assertThrowsIo { transport.execute(BackendRequest(method = "GET", url = "not a url/v1/balance")) }
    }

    /** Проверяет, что приостанавливающий вызов закончился исключением ввода-вывода. */
    private suspend fun assertThrowsIo(call: suspend () -> Unit) {
        // Исключение вызова; null — вызов закончился без ошибки ввода-вывода.
        val thrown = try {
            call()
            null
        } catch (error: IOException) {
            error
        }
        assertNotNull(thrown)
    }

    /** Принимает одно соединение, читает запрос целиком и отвечает; итог — записанный запрос. */
    private fun serveOnce(status: String, body: String): Future<RecordedRequest> = executor.submit(
        Callable {
            serverSocket.accept().use { socket ->
                // Запрос клиента: строка запроса, заголовки и тело.
                val request = readRequest(socket.getInputStream())
                // Тело ответа в UTF-8: длина в заголовке — в байтах.
                val payload = body.toByteArray(Charsets.UTF_8)
                // Заголовки ответа; соединение закрывается, чтобы OkHttp не ждал следующего ответа.
                val head = "HTTP/1.1 $status\r\nContent-Type: application/json; charset=utf-8\r\n" +
                    "Content-Length: ${payload.size}\r\nConnection: close\r\n\r\n"
                socket.getOutputStream().apply {
                    write(head.toByteArray(Charsets.US_ASCII))
                    write(payload)
                    flush()
                }
                request
            }
        },
    )

    /** Читает HTTP-запрос: заголовки до пустой строки, затем тело длиной `Content-Length`. */
    private fun readRequest(input: InputStream): RecordedRequest {
        // Байты заголовков до пустой строки.
        val head = ByteArrayOutputStream()
        while (!head.toString(Charsets.US_ASCII.name()).endsWith("\r\n\r\n")) {
            // Очередной байт запроса; -1 — клиент закрыл соединение раньше времени.
            val byte = input.read()
            if (byte < 0) break
            head.write(byte)
        }
        // Строки заголовков: первая — строка запроса.
        val lines = head.toString(Charsets.US_ASCII.name()).trim().split("\r\n")
        // Заголовки с именами в нижнем регистре.
        val headers = lines.drop(1).associate { line ->
            line.substringBefore(':').trim().lowercase() to line.substringAfter(':').trim()
        }
        // Тело запроса по длине из заголовка.
        val length = headers["content-length"]?.toInt() ?: 0
        val body = ByteArray(length)
        // Сколько байт тела уже прочитано.
        var read = 0
        while (read < length) {
            // Сколько байт пришло за это чтение.
            val count = input.read(body, read, length - read)
            if (count < 0) break
            read += count
        }
        return RecordedRequest(line = lines.first(), headers = headers, body = String(body, 0, read, Charsets.UTF_8))
    }

    /**
     * Запрос, каким его увидел сервер теста.
     *
     * @property line строка запроса: метод, путь, версия.
     * @property headers заголовки; имена — в нижнем регистре.
     * @property body тело в UTF-8.
     */
    private data class RecordedRequest(val line: String, val headers: Map<String, String>, val body: String)

    /** Данные тестов. */
    private companion object {
        /** Сколько тест ждёт сервер теста, секунды. */
        const val WAIT_SECONDS = 10L

        /** Тело запроса с символами вне ASCII: проверяет кодировку UTF-8. */
        const val REQUEST_BODY = """{"app_account_token":"0b9f4c1e-7a53-4d0e-9c1f-2f6f3c8a1b77","note":"Сова → ü"}"""
    }
}
