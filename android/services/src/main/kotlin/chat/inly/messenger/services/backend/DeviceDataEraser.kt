/*
 * DeviceDataEraser.kt
 * Inly Android · Services · Сервер Inly · Данные
 *
 * Что делает: описывает «Удалить мои данные»: сервер стирает данные устройства, телефон — настройки и сообщения.
 * Зачем: требование политики Play (удаление по запросу) и Data safety; Настройки проверяются фейком.
 * Связи: реализует StoredDeviceDataEraser; читает SettingsViewModel (раздел «Мои данные»).
 */

package chat.inly.messenger.services.backend

/** «Удалить мои данные». */
public interface DeviceDataEraser {
    /** Стирает данные на сервере, затем на телефоне; отказ сервера — на телефоне ничего не стирается. */
    public suspend fun erase(): BackendResult<Unit>
}
