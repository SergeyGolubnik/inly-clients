/*
 * StorageViewModelTest.kt
 * Inly Android · Настройки · Тесты · Данные и хранилище
 *
 * Что делает: проверяет экран «Данные и хранилище»: правила автозагрузки меняются по видам, размер файлов
 * пересчитывается при открытии, «Удалить файлы» спрашивает и стирает файлы только после «Удалить».
 * Зачем: ошибка здесь — потерянные файлы без вопроса или правило не того вида (фото вместо видео).
 * Связи: проверяет StorageViewModel с FakeMessagesService и FakeChatPreferences.
 */

package chat.inly.messenger.features.communication.settings

import chat.inly.messenger.features.communication.settings.storage.StorageKind
import chat.inly.messenger.features.communication.settings.storage.StorageViewModel
import chat.inly.messenger.models.messages.AutoDownloadRule
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.testing.FakeAttachmentPreparer
import chat.inly.messenger.services.testing.FakeChatPreferences
import chat.inly.messenger.services.testing.FakeMessagesService
import chat.inly.messenger.services.testing.FakeVoicePlayer
import chat.inly.messenger.services.testing.FakeVoiceRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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

/** Тесты экрана «Данные и хранилище». */
@OptIn(ExperimentalCoroutinesApi::class)
class StorageViewModelTest {
    /** Сообщения и файлы вложений. */
    private val messages = FakeMessagesService()

    /** Настройки чатов. */
    private val prefs = FakeChatPreferences()

    /** Главный диспетчер — диспетчер теста. */
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** По умолчанию как на iOS: фото всегда, видео и документы — по Wi‑Fi. */
    @Test
    fun defaultsMatchIos() = runTest {
        // Когда: экран открыт.
        val policy = open().uiState.value.policy

        // Тогда: фото — везде, остальное — по Wi‑Fi.
        assertEquals(AutoDownloadRule.ALWAYS, policy.photos)
        assertEquals(AutoDownloadRule.WIFI, policy.videos)
        assertEquals(AutoDownloadRule.WIFI, policy.documents)
    }

    /** Правило меняется только у своего вида. */
    @Test
    fun ruleChangesOnlyItsKind() = runTest {
        // Дано: экран открыт.
        val viewModel = open()

        // Когда: видео — «Никогда», документы — «Везде».
        viewModel.onRule(StorageKind.VIDEOS, AutoDownloadRule.NEVER)
        viewModel.onRule(StorageKind.DOCUMENTS, AutoDownloadRule.ALWAYS)
        advanceUntilIdle()

        // Тогда: фото прежние, остальные новые.
        // Правила после выбора.
        val policy = viewModel.uiState.value.policy
        assertEquals(AutoDownloadRule.ALWAYS, policy.photos)
        assertEquals(AutoDownloadRule.NEVER, policy.videos)
        assertEquals(AutoDownloadRule.ALWAYS, policy.documents)
    }

    /** Удаление файлов: вопрос, «Отмена» ничего не стирает, «Удалить» стирает и обнуляет размер. */
    @Test
    fun clearAsksThenErasesFiles() = runTest {
        // Дано: файлы занимают 5 МБ.
        messages.filesSize = FIVE_MB
        // ViewModel под проверкой.
        val viewModel = open()
        viewModel.onAppear()
        advanceUntilIdle()
        assertEquals(FIVE_MB, viewModel.uiState.value.usedBytes)

        // Когда: «Удалить файлы», затем «Отмена».
        viewModel.onAskClear()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.confirmsClear)
        viewModel.onClearAnswered(confirmed = false)
        advanceUntilIdle()

        // Тогда: вопрос закрыт, файлы целы.
        assertFalse(viewModel.uiState.value.confirmsClear)
        assertFalse("forgetLocalFiles" in messages.calls)

        // Когда: «Удалить файлы», затем «Удалить».
        viewModel.onAskClear()
        viewModel.onClearAnswered(confirmed = true)
        advanceUntilIdle()

        // Тогда: файлы стёрты, размер — ноль.
        assertTrue("forgetLocalFiles" in messages.calls)
        assertEquals(0L, viewModel.uiState.value.usedBytes)
    }

    /** ViewModel с подпиской на состояние. */
    private fun TestScope.open(): StorageViewModel {
        // ViewModel под проверкой.
        val viewModel = StorageViewModel(
            ChatServices(messages, prefs, FakeAttachmentPreparer(), FakeVoiceRecorder(), FakeVoicePlayer()),
        )
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        advanceUntilIdle()
        return viewModel
    }

    /** Значения тестов. */
    private companion object {
        /** Пять мегабайт. */
        const val FIVE_MB = 5_242_880L
    }
}
