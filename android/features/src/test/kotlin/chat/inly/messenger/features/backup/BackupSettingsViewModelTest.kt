/*
 * BackupSettingsViewModelTest.kt
 * Inly Android · Тесты · Копия переписки
 *
 * Что делает: проверяет раздел «Копия переписки»: флажок уходит в ядро копии, «Видео» меняет только видео, а
 * «Выбрать аккаунт Google» не запускает окно, когда доступа уже не нужно.
 * Зачем: раздел ничего не решает сам — он обязан звать команды ядра и не открывать пустое окно Google (C-0065).
 * Связи: BackupSettingsViewModel, FakeChatBackup.
 */

package chat.inly.messenger.features.backup

import chat.inly.messenger.services.backup.BackupAccess
import chat.inly.messenger.services.backup.BackupOptions
import chat.inly.messenger.services.backup.BackupState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты ViewModel раздела «Копия переписки». */
@OptIn(ExperimentalCoroutinesApi::class)
class BackupSettingsViewModelTest {
    /** Главный диспетчер — диспетчер теста: ViewModel работает в своей области. */
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Флажок: значение уходит в ядро копии как есть. */
    @Test
    fun toggleCallsSetEnabled() = runTest {
        // Дано: копия включена по умолчанию.
        val backup = FakeChatBackup()
        val viewModel = BackupSettingsViewModel(backup)

        // Когда: флажок выключили.
        viewModel.onToggle(false)

        // Тогда: ядро копии получило ровно это значение.
        assertEquals(listOf(false), backup.enabledValues)
        assertFalse(viewModel.uiState.value.enabled)
    }

    /** «Видео» меняет только видео: «Фото и файлы» остаются включёнными. */
    @Test
    fun videoTogglesOnlyVideo() = runTest {
        // Дано: вложения включены, видео — нет.
        val backup = FakeChatBackup(BackupState(enabled = true, options = BackupOptions(media = true, video = false)))
        val viewModel = BackupSettingsViewModel(backup)

        // Когда: включили видео.
        viewModel.onVideo(true)

        // Тогда: вложения не тронуты, видео включено.
        val sent = backup.optionsValues.single()
        assertTrue(sent.video)
        assertTrue(sent.media)
        assertTrue(viewModel.uiState.value.options.video)
    }

    /** «Фото и файлы» меняют только вложения. */
    @Test
    fun mediaTogglesOnlyMedia() = runTest {
        // Дано: видео включено, вложений нет.
        val backup = FakeChatBackup(BackupState(options = BackupOptions(media = false, video = true)))
        val viewModel = BackupSettingsViewModel(backup)

        // Когда: включили вложения.
        viewModel.onMedia(true)

        // Тогда: видео не тронуто, вложения включены.
        val sent = backup.optionsValues.single()
        assertTrue(sent.media)
        assertTrue(sent.video)
    }

    /** «Выбрать аккаунт Google»: окно не запускается, когда ядро не отдало намерение. */
    @Test
    fun chooseAccountWithoutIntentDoesNotLaunch() = runTest {
        // Дано: доступа к Диску ещё нет — окно Google не отдаётся.
        val backup = FakeChatBackup(BackupState(access = BackupAccess.NEEDS_ACCOUNT))
        val viewModel = BackupSettingsViewModel(backup)
        // Открывалось ли окно Google.
        var launched = false

        // Когда: нажато «Выбрать аккаунт Google».
        viewModel.onChooseAccount { launched = true }
        advanceUntilIdle()

        // Тогда: ядро спросили один раз, окно не открывали.
        assertEquals(1, backup.connectCalls)
        assertFalse(launched)
    }
}
