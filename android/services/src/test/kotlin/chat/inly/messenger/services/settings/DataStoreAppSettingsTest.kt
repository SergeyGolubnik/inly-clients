/*
 * DataStoreAppSettingsTest.kt
 * Inly Android · Services · Тесты · Настройки
 *
 * Что делает: проверяет настройки на настоящем DataStore: адрес сервера по умолчанию, запись своего адреса и
 * возврат к умолчанию.
 * Зачем: от адреса сервера зависит, куда уходят регистрация и деньги; пустая запись не должна оставить
 * приложение без сервера.
 * Связи: проверяет DataStoreAppSettings с testSettingsStore.
 */

package chat.inly.messenger.services.settings

import chat.inly.messenger.core.constants.AppLinks
import chat.inly.messenger.services.testing.testSettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Тесты настроек приложения. */
class DataStoreAppSettingsTest {
    /** Временная папка для файла настроек; удаляется после теста. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Без записи адрес сервера — по умолчанию; свой адрес запоминается без пробелов по краям. */
    @Test
    fun backendUrlDefaultsAndPersists() = runTest {
        // Дано: настройки новой установки.
        val settings = settings()
        assertEquals(AppLinks.DEFAULT_BACKEND_ADDRESS, settings.backendUrl.first())

        // Когда: разработчик задал свой адрес.
        settings.setBackendUrl("  http://10.0.2.2:8787 ")

        // Тогда: он и отдаётся.
        assertEquals("http://10.0.2.2:8787", settings.backendUrl.first())
    }

    /** Пустое значение и `null` возвращают адрес по умолчанию. */
    @Test
    fun blankBackendUrlRestoresDefault() = runTest {
        // Дано: задан свой адрес.
        val settings = settings()
        settings.setBackendUrl("http://10.0.2.2:8787")

        // Когда: адрес стёрт пустой строкой, задан снова и стёрт через null.
        settings.setBackendUrl("   ")
        assertEquals(AppLinks.DEFAULT_BACKEND_ADDRESS, settings.backendUrl.first())
        settings.setBackendUrl("http://10.0.2.2:8787")
        settings.setBackendUrl(null)

        // Тогда: снова адрес по умолчанию.
        assertEquals(AppLinks.DEFAULT_BACKEND_ADDRESS, settings.backendUrl.first())
    }

    /** Настройки на хранилище во временном файле; оно работает в фоновой области теста. */
    private fun TestScope.settings(): DataStoreAppSettings =
        DataStoreAppSettings(testSettingsStore(backgroundScope, folder.root), AppLinks.DEFAULT_BACKEND_ADDRESS)
}
