/*
 * StoredDeviceDataEraser.kt
 * Inly Android · Services · Сервер Inly · Данные
 *
 * Что делает: удаляет аккаунт на сервере. На телефоне оставляет историю, вложения, фото и настройки.
 * Зачем: очистка телефона после переноса — отдельное действие, требующее согласия пользователя.
 * Связи: реализует DeviceDataEraser; создаёт ServicesGraph.
 */

package chat.inly.messenger.services.backend

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.communication.AvatarService
import chat.inly.messenger.services.messages.MessagesSession
import java.io.IOException

/**
 * Удаление данных.
 *
 * @property backend сервер Inly.
 * @property store настройки приложения.
 * @property avatars фото профиля на телефоне.
 * @property messages сообщения на телефоне: история и файлы вложений.
 * @property forgetReturn стереть ключ автоматического возврата из облачного хранилища телефона (C-0125).
 * @property forget забыть устройство и стереть всё приложение, как после установки (только [eraseLocal]; на Android —
 *   `clearApplicationUserData`, процесс закрывается).
 */
internal class StoredDeviceDataEraser(
    private val backend: BackendClient,
    private val store: DataStore<Preferences>,
    private val avatars: AvatarService,
    private val messages: MessagesSession,
    private val forgetReturn: suspend () -> Unit = {},
    private val forget: suspend () -> Unit = {},
) : DeviceDataEraser {
    /** Стирает данные. */
    override suspend fun erase(): BackendResult<Unit> {
        // Итог сервера.
        val result = backend.deleteDevice()
        if (result is BackendResult.Failure) {
            AppLog.note("удаление данных: сервер отказал (${result.error})")
            return result
        }
        messages.deactivate()
        forgetReturn()
        AppLog.note("удаление на сервере подтверждено")
        return result
    }

    /** Стирает данные только на телефоне (после переноса на новый телефон). */
    override suspend fun eraseLocal() {
        clearPhone()
        forgetReturn()
        forget()
        AppLog.note("данные на телефоне стёрты после переноса")
    }

    /** Локальная очистка по отдельному подтверждению после переноса. */
    private suspend fun clearPhone() {
        avatars.clearLocal()
        messages.eraseAll()
        try {
            store.edit { preferences -> preferences.clear() }
        } catch (error: IOException) {
            AppLog.note("удаление данных: настройки не стёрты (${error.javaClass.simpleName})")
        }
    }
}
