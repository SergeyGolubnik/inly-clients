/*
 * AuthorizedGateway.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: описывает «сырой» запрос от имени устройства: клиент подставляет токен (регистрируя устройство, если
 * токена нет) и повторяет запрос один раз после 401; ответ возвращается телом текстом.
 * Зачем: «Общение» и фото профиля шлют свои запросы тем же клиентом, но разбирают ответы сами; отдельный интерфейс
 * не раздувает HttpBackendClient (предел функций класса, detekt).
 * Связи: даёт HttpBackendClient (свойство `gateway`); пользуются HttpCommunicationBackend и HttpAvatarBackend.
 */

package chat.inly.messenger.services.backend

/** Запрос с токеном устройства. */
internal interface AuthorizedGateway {
    /**
     * Отправляет запрос и возвращает тело ответа текстом.
     *
     * @param method метод HTTP.
     * @param path путь относительно адреса сервера.
     * @param body тело в JSON; `null` — без тела.
     * @param binary ответ — файл: тело придёт в base64.
     * @param rawBody тело — base64 сырых байт (часть вложения): уйдёт как `application/octet-stream`.
     */
    suspend fun send(
        method: String,
        path: String,
        body: String?,
        binary: Boolean,
        rawBody: Boolean = false,
    ): BackendResult<String>
}
