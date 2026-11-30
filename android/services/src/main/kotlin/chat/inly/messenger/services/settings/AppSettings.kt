/*
 * AppSettings.kt
 * Inly Android · Services · Настройки
 *
 * Что делает: описывает настройки приложения как потоки значений и команды записи.
 * Зачем: экраны и сервисы подписываются на настройку и сразу видят её изменение; хранилище (DataStore) скрыто за
 * интерфейсом. В Фазе 2 настройка одна — адрес сервера; режим ассистента, голос, чувствительность и языки
 * добавляются вместе со своими экранами.
 * Связи: реализация — DataStoreAppSettings; читает клиент сервера (адрес), позже — раздел разработчика.
 * Аналог на iOS — AppSettings.swift.
 */

package chat.inly.messenger.services.settings

import kotlinx.coroutines.flow.Flow

/** Настройки приложения. */
public interface AppSettings {
    /** Адрес сервера Inly: заданный разработчиком или адрес по умолчанию. */
    public val backendUrl: Flow<String>

    /** Запоминает адрес сервера; `null` или пустая строка возвращают адрес по умолчанию. */
    public suspend fun setBackendUrl(value: String?)
}
