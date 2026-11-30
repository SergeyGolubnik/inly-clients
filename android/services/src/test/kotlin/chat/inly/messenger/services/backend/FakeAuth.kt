/*
 * FakeAuth.kt
 * Inly Android · Services · тесты
 *
 * Что делает: «сервер» входа по ключу для тестов (C-0009): challenge, регистрация и новый токен.
 * Зачем: тесты клиента получают токен так же, как от боевого сервера.
 * Связи: используют транспорты тестов клиента сервера.
 */

package chat.inly.messenger.services.backend

import java.net.HttpURLConnection.HTTP_OK

/** Ответы маршрутов входа v1/auth. */
internal object FakeAuth {
    /** Id устройства, который выдаёт «сервер». */
    const val DEVICE_ID = "7d1f0c2e-3b4a-4c5d-8e9f-0a1b2c3d4e5f"

    /** Запрос — к маршрутам входа. */
    fun handles(request: BackendRequest): Boolean = request.url.contains("/v1/auth/")

    /** Ответ входа; регистрация и новый токен выдают [token]. */
    fun reply(request: BackendRequest, token: String): BackendResponse = BackendResponse(
        HTTP_OK,
        when {
            request.url.endsWith(BackendEndpoint.AUTH_CHALLENGE) -> """{"challenge":"c-1","expires_at":0}"""
            request.url.endsWith(BackendEndpoint.AUTH_REGISTER) ->
                """{"device_id":"$DEVICE_ID","account_id":"$DEVICE_ID","token":"$token","token_expires_at":0}"""
            else -> """{"token":"$token","token_expires_at":0}"""
        },
    )
}
