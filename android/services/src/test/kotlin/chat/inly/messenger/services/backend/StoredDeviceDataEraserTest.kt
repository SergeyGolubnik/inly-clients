/*
 * StoredDeviceDataEraserTest.kt
 * Inly Android · Services · Удаление аккаунта
 *
 * Что делает: сверяет влияние удаления на данные телефона.
 * Зачем: очистка приложения после переноса и удаление аккаунта на сервере — разные действия.
 * Связи: StoredDeviceDataEraser, FakeMessagesService, FakeAvatarService.
 */

package chat.inly.messenger.services.backend

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import chat.inly.messenger.services.testing.FakeAvatarService
import chat.inly.messenger.services.testing.FakeBackendClient
import chat.inly.messenger.services.testing.FakeMessagesService
import chat.inly.messenger.services.testing.testSettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Удаление проверяется на временных настройках и фейковой переписке. */
class StoredDeviceDataEraserTest {
    /** Папка изолированного хранилища. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Ни при отказе, ни при подтверждении с сервера не стираем историю, фото, настройки. */
    @Test
    fun serverDeletionKeepsLocalData() = runTest {
        // Данные телефона.
        val store = testSettingsStore(backgroundScope, folder.root)
        val setting = stringPreferencesKey("name")
        store.edit { it[setting] = "Alice" }
        // Локальное фото профиля.
        val avatars = FakeAvatarService()
        avatars.setMyPhoto("avatar".toByteArray())
        // Журнал обращений к истории.
        val messages = FakeMessagesService()
        // Сначала обрыв соединения.
        val backend = FakeBackendClient(BackendResult.Failure(BackendError.Network))
        // Отдельное удаление со старого телефона вызываться не должно.
        val eraser = StoredDeviceDataEraser(backend, store, avatars, messages) { error("unexpected local wipe") }
        assertEquals(BackendResult.Failure(BackendError.Network), eraser.erase())
        assertTrue(messages.calls.isEmpty())
        backend.deleteResult = BackendResult.Success(Unit)
        assertEquals(BackendResult.Success(Unit), eraser.erase())
        assertEquals(listOf("deactivate"), messages.calls)
        assertNotNull(avatars.myPhoto.value)
        assertEquals("Alice", store.data.first()[setting])
    }

    /** Локальное стирание после переноса не удаляет аккаунт на сервере. */
    @Test
    fun explicitLocalWipeStillClearsHistory() = runTest {
        // Явная команда только на старом телефоне.
        val backend = FakeBackendClient()
        val messages = FakeMessagesService()
        val store = testSettingsStore(backgroundScope, folder.root)
        var forgotten = false
        StoredDeviceDataEraser(backend, store, FakeAvatarService(), messages) { forgotten = true }.eraseLocal()
        assertTrue(forgotten)
        assertEquals(listOf("eraseAll"), messages.calls)
        assertEquals(0, backend.deleteCalls)
    }
}
