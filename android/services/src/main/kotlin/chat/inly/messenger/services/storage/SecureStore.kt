/*
 * SecureStore.kt
 * Inly Android · Services · Хранилища
 *
 * Что делает: описывает хранилище секретов устройства: строка по ключу.
 * Зачем: идентичность устройства и токен сервера лежат отдельно от обычных настроек и зашифрованы
 * (.tech/conventions.md §12); сервисы работают с интерфейсом, а тесты — с хранилищем в памяти.
 * Связи: реализация — KeystoreSecureStore; в тестах — InMemorySecureStore (testFixtures); пользуется DeviceIdentity.
 * Аналог на iOS — KeychainStore.
 */

package chat.inly.messenger.services.storage

/** Хранилище секретов: читать и писать — только с фонового потока, обе операции блокирующие. */
public interface SecureStore {
    /** Значение по ключу [key]; `null` — записи нет или её не удалось расшифровать. */
    public fun get(key: String): String?

    /** Наличие записи без расшифровки там, где это возможно. */
    public fun contains(key: String): Boolean = get(key) != null

    /** Записывает [value] по ключу [key]; `null` удаляет запись. */
    public fun set(key: String, value: String?)
}
