/*
 * InMemorySecureStore.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: хранит секреты в памяти вместо Android Keystore.
 * Зачем: идентичность устройства и клиент сервера проверяются юнит-тестами без телефона.
 * Связи: подменяет SecureStore; боевая реализация — KeystoreSecureStore.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.storage.SecureStore
import java.util.concurrent.ConcurrentHashMap

/** Секретное хранилище в памяти. */
public class InMemorySecureStore : SecureStore {
    /** Записи хранилища; тест может читать их напрямую. */
    public val values: MutableMap<String, String> = ConcurrentHashMap()

    /** Значение по ключу или `null`. */
    override fun get(key: String): String? = values[key]

    /** Записывает значение; `null` удаляет запись. */
    override fun set(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
}
