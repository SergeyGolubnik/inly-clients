/*
 * DeviceDataEraser.kt
 * Inly Android · Services · Сервер Inly · Данные
 *
 * Что делает: разделяет удаление аккаунта на сервере и локальную очистку после переноса.
 * Зачем: требование политики Play (удаление по запросу) и Data safety; Настройки проверяются фейком.
 * Связи: реализует StoredDeviceDataEraser; читает SettingsViewModel (раздел «Мои данные»).
 */

package chat.inly.messenger.services.backend

/** «Удалить мои данные». */
public interface DeviceDataEraser {
    /** Удаляет аккаунт на сервере или отвязывает связанный компьютер. История на телефоне сохраняется. */
    public suspend fun erase(): BackendResult<Unit>

    /**
     * Стирает данные только на телефоне, сервер не трогает: учётная запись перенесена на новый телефон (C-0065) —
     * на сервере она теперь его. После — приложение как после установки.
     */
    public suspend fun eraseLocal()
}
