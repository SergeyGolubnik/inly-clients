/*
 * BackendRequest.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: описывает один HTTP-запрос к серверу Inly без привязки к библиотеке.
 * Зачем: клиент собирает запрос как данные, а отправляет его транспорт; в тестах по этим данным проверяется, что
 * именно ушло бы на сервер.
 * Связи: создаёт HttpBackendClient; отправляют OkHttpBackendTransport и StubBackendTransport.
 */

package chat.inly.messenger.services.backend

/**
 * HTTP-запрос к серверу.
 *
 * @property method метод: `GET`, `POST`, `PUT`, `PATCH` или `DELETE`.
 * @property url полный адрес: адрес сервера и путь.
 * @property bearer токен для заголовка `Authorization: Bearer …`; `null` — запрос без авторизации.
 * @property body тело в JSON; `null` — без тела.
 * @property timeoutSeconds свой срок запроса, с; `null` — общий срок клиента.
 * @property binary ответ — файл (фото профиля): тело приходит в base64, а не текстом.
 * @property rawBody тело — base64 сырых байт (часть вложения): уходит как `application/octet-stream`, а не JSON.
 */
internal data class BackendRequest(
    val method: String,
    val url: String,
    val bearer: String? = null,
    val body: String? = null,
    val timeoutSeconds: Long? = null,
    val binary: Boolean = false,
    val rawBody: Boolean = false,
)
