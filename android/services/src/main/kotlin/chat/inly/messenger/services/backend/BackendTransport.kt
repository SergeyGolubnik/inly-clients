/*
 * BackendTransport.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: описывает транспорт — то, что отправляет HTTP-запрос и возвращает ответ.
 * Зачем: вся логика клиента (регистрация, повтор после 401, разбор ошибок) проверяется фейковым транспортом без
 * сети; флаг `stubBackend` подменяет только транспорт, поэтому остальной путь — боевой.
 * Связи: реализации — OkHttpBackendTransport (сеть), StubBackendTransport (отладка), FakeBackendTransport (тесты);
 * пользуется HttpBackendClient.
 */

package chat.inly.messenger.services.backend

import java.io.IOException

/** Транспорт запросов к серверу Inly. */
internal fun interface BackendTransport {
    /**
     * Отправляет запрос и возвращает ответ с любым статусом.
     *
     * @throws IOException запрос не дошёл или ответ не пришёл: нет сети, таймаут, неверный адрес.
     */
    @Throws(IOException::class)
    suspend fun execute(request: BackendRequest): BackendResponse
}
