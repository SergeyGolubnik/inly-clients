/*
 * ConfigCache.kt
 * Inly Android · Services · Конфиг сервера
 *
 * Что делает: описывает кэш последнего валидного ответа `GET /v1/config` (текст ответа).
 * Зачем: ServerDirectory проверяется в тестах с кэшем в памяти; в приложении — DataStore.
 * Связи: реализация — DataStoreConfigCache; пользуется ServerDirectory.
 */

package chat.inly.messenger.services.config

/** Кэш последнего валидного конфига (текст ответа сервера). */
internal interface ConfigCache {
    /** Сохранённый текст или `null`. */
    suspend fun read(): String?

    /** Сохраняет текст. */
    suspend fun write(body: String)
}
