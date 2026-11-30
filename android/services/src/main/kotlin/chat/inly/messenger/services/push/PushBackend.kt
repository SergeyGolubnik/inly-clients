/*
 * PushBackend.kt
 * Inly Android · Services · Пуши
 *
 * Что делает: внутренний контракт сервера пушей: профиль устройства и касание пуша.
 * Зачем: сервис пушей проверяется без сети; реализует контракт клиент сервера Inly (как расширение
 * BackendSessionClient+Push на iOS), поэтому токен устройства, регистрация и повтор после 401 — общие.
 * Связи: HttpBackendClient (боевая), StoredPushService, BackendPushTaps; контракт — GlassesVoice `backend/API.md`.
 */

package chat.inly.messenger.services.push

import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.PushRegisterRequest

/** Сервер пушей. */
internal interface PushBackend {
    /** Отправляет профиль устройства [profile] (`POST /v1/push/register`). */
    suspend fun registerPush(profile: PushRegisterRequest): BackendResult<Unit>

    /**
     * Отмечает касание пуша (`POST /v1/push/opened`).
     *
     * @return засчитано ли открытие (один раз и только устройству, которому пуш отправлен).
     */
    suspend fun pushOpened(sendId: String): BackendResult<Boolean>
}
