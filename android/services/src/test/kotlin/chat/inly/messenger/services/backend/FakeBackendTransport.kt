/*
 * FakeBackendTransport.kt
 * Inly Android · Services · Тесты · Сервер Inly
 *
 * Что делает: заменяет сеть в тестах клиента сервера: записывает запросы и отвечает так, как задал тест.
 * Зачем: регистрация, повтор после 401 и разбор ошибок проверяются без сети; тест видит, что именно ушло бы на
 * сервер.
 * Связи: подменяет BackendTransport (внутренний интерфейс модуля, поэтому фейк лежит в тестах, а не в
 * testFixtures); используют HttpBackendClientTest.
 */

package chat.inly.messenger.services.backend

import java.net.HttpURLConnection

/**
 * Транспорт в памяти.
 *
 * @property handler ответ на запрос; может приостанавливаться (`delay`) и бросать IOException.
 */
internal class FakeBackendTransport(
    var handler: suspend (BackendRequest) -> BackendResponse = { BackendResponse(HttpURLConnection.HTTP_OK, "{}") },
) : BackendTransport {
    /** Запросы по порядку отправки. */
    val requests = mutableListOf<BackendRequest>()

    /** Записывает запрос и отвечает обработчиком теста. */
    override suspend fun execute(request: BackendRequest): BackendResponse {
        // Challenge входа (C-0009) не записывается: тесты считают запросы, а он — служебный шаг каждого входа.
        if (!request.url.endsWith(BackendEndpoint.AUTH_CHALLENGE)) requests += request
        return handler(request)
    }

    /** Пути запросов по порядку — для проверки последовательности «регистрация → запрос». */
    fun paths(): List<String> = requests.map { request -> request.url.substringAfter("://").substringAfter('/') }
}
