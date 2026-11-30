/*
 * BackendJson.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: хранит настройку JSON для обмена с сервером Inly.
 * Зачем: контракт меняется только обратно совместимо (ADR-A11): сервер может добавить поле, и старое приложение
 * обязано его пропустить; значения по умолчанию (`platform`) уходят в запрос явно.
 * Связи: пользуются HttpBackendClient, StubBackendTransport и тесты DTO.
 */

package chat.inly.messenger.services.backend.dto

import kotlinx.serialization.json.Json

/** Настройка JSON сервера. */
internal object BackendJson {
    /** Формат: неизвестные поля пропускаются, значения по умолчанию пишутся, `null` в запрос не пишется. */
    val format: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
}
