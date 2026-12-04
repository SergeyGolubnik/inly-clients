/*
 * StoredDeviceDataEraser.kt
 * Inly Android · Services · Сервер Inly · Данные
 *
 * Что делает: просит сервер удалить данные устройства (`POST /v1/delete`), затем стирает на телефоне настройки
 * (DataStore целиком), фото профиля и сообщения.
 * Зачем: после удаления приложение как после установки: онбординг и новая регистрация; UUID в защищённом хранилище
 * остаётся — сервер всё равно помнит его, чтобы не дать бесплатный старт снова.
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
 * @property forget забыть устройство и стереть всё приложение, как после установки (только [eraseLocal]; на Android —
 *   `clearApplicationUserData`, процесс закрывается).
 */
internal class StoredDeviceDataEraser(
    private val backend: BackendClient,
    private val store: DataStore<Preferences>,
    private val avatars: AvatarService,
    private val messages: MessagesSession,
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
        clearPhone()
        AppLog.note("данные устройства удалены")
        return result
    }

    /** Стирает данные только на телефоне (после переноса на новый телефон). */
    override suspend fun eraseLocal() {
        clearPhone()
        forget()
        AppLog.note("данные на телефоне стёрты после переноса")
    }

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
