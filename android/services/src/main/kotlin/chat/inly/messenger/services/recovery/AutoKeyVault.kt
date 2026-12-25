/*
 * AutoKeyVault.kt
 * Inly Android · Services · Автоматический возврат
 *
 * Что делает: контракт хранилища ключей автоматического возврата, которое переезжает на новый телефон.
 * Зачем: логика AutoRestore проверяется без Google Play services.
 * Связи: реализация — BlockStoreVault; пользуется AutoRestore.
 */

package chat.inly.messenger.services.recovery

/** Хранилище ключей с облачной копией. */
internal interface AutoKeyVault {
    /** Копия в облаке возможна и зашифрована сквозным шифрованием. */
    suspend fun available(): Boolean

    /** Все ключи, новые первыми; `null` — прочитать не удалось. */
    suspend fun list(): List<AutoKey>?

    /** Сохранить или обновить ключ; `false` — не сохранён. */
    suspend fun save(key: AutoKey): Boolean

    /** Стереть ключ [id] здесь и в облачной копии. */
    suspend fun remove(id: String)
}
