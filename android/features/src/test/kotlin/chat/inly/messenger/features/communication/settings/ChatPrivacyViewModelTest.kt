/*
 * ChatPrivacyViewModelTest.kt
 * Inly Android · Настройки · Тесты · Конфиденциальность в чатах
 *
 * Что делает: проверяет экран «Конфиденциальность в чатах»: значения читаются с сервера, изменение меняет только своё
 * поле, отказ сервера возвращает прежнее значение и показывает сообщение.
 * Зачем: выключение взаимное; лишнее поле или молчаливый отказ выключили бы «Прочитано» без ведома человека.
 * Связи: проверяет ChatPrivacyViewModel с MessagePrivacyService-заглушкой.
 */

package chat.inly.messenger.features.communication.settings

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.settings.privacy.ChatPrivacyViewModel
import chat.inly.messenger.services.messages.MessagePrivacy
import chat.inly.messenger.services.messages.MessagePrivacyService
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты экрана «Конфиденциальность в чатах». */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatPrivacyViewModelTest {
    /** Сервер под тестом. */
    private val privacy = FakePrivacy()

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

    /** До ответа сервера переключатели недоступны; потом показывают значения сервера. */
    @Test
    fun readsServerValuesOnAppear() = runTest {
        // Дано: на сервере «Был в сети» выключено.
        privacy.current = MessagePrivacy(readReceipts = true, lastSeen = false)
        // ViewModel под проверкой.
        val viewModel = ChatPrivacyViewModel(privacy, chat.inly.messenger.services.testing.FakeChatPreferences())
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        assertFalse(viewModel.uiState.value.isReady)

        // Когда: экран открыт.
        viewModel.onAppear()
        advanceUntilIdle()

        // Тогда: значения сервера, переключатели доступны.
        assertTrue(viewModel.uiState.value.isReady)
        assertTrue(viewModel.uiState.value.readReceipts)
        assertFalse(viewModel.uiState.value.lastSeen)
    }

    /** Изменение уходит одним полем; второе остаётся прежним. */
    @Test
    fun changeSendsOnlyItsField() = runTest {
        // Дано: значения прочитаны.
        val viewModel = ready()

        // Когда: выключено «Прочитано».
        viewModel.onReadReceipts(false)
        advanceUntilIdle()

        // Тогда: ушло одно поле, на экране итог сервера.
        assertEquals(listOf(false to null), privacy.updates)
        assertFalse(viewModel.uiState.value.readReceipts)
        assertTrue(viewModel.uiState.value.lastSeen)
        assertNull(viewModel.uiState.value.error)
    }

    /** Отказ сервера: значение возвращается, над переключателями — сообщение. */
    @Test
    fun failureRestoresValueAndExplains() = runTest {
        // Дано: значения прочитаны, сервер отказывает.
        val viewModel = ready()
        privacy.fails = true

        // Когда: выключено «Был в сети».
        viewModel.onLastSeen(false)
        advanceUntilIdle()

        // Тогда: переключатель на прежнем месте, сообщение показано.
        assertTrue(viewModel.uiState.value.lastSeen)
        assertEquals(UiText.Res(R.string.communication_settings_privacyFailed), viewModel.uiState.value.error)
    }

    /** Нет ответа при открытии: переключатели недоступны, сообщение показано. */
    @Test
    fun unavailableServerKeepsTogglesOff() = runTest {
        // Дано: сервер недоступен.
        privacy.fails = true
        // ViewModel под проверкой.
        val viewModel = ChatPrivacyViewModel(privacy, chat.inly.messenger.services.testing.FakeChatPreferences())
        viewModel.uiState.onEach { }.launchIn(backgroundScope)

        // Когда: экран открыт.
        viewModel.onAppear()
        advanceUntilIdle()

        // Тогда: не готов, сообщение есть; изменение игнорируется.
        assertFalse(viewModel.uiState.value.isReady)
        assertEquals(UiText.Res(R.string.communication_settings_privacyFailed), viewModel.uiState.value.error)
        viewModel.onReadReceipts(false)
        advanceUntilIdle()
        assertTrue(privacy.updates.isEmpty())
    }

    /** ViewModel с прочитанными значениями. */
    private fun TestScope.ready(): ChatPrivacyViewModel {
        // ViewModel под проверкой.
        val viewModel = ChatPrivacyViewModel(privacy, chat.inly.messenger.services.testing.FakeChatPreferences())
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        viewModel.onAppear()
        advanceUntilIdle()
        return viewModel
    }

    /** Сервер приватности в памяти. */
    private class FakePrivacy : MessagePrivacyService {
        /** Значения «на сервере». */
        var current = MessagePrivacy()

        /** Сервер отказывает. */
        var fails = false

        /** Запросы изменения: «Прочитано» и «Был в сети» (`null` — не менялось). */
        val updates = mutableListOf<Pair<Boolean?, Boolean?>>()

        /** Читает значения. */
        override suspend fun load(): MessagePrivacy? = current.takeUnless { fails }

        /** Меняет значения. */
        override suspend fun update(readReceipts: Boolean?, lastSeen: Boolean?): MessagePrivacy? {
            if (fails) return null
            updates += readReceipts to lastSeen
            current = MessagePrivacy(readReceipts ?: current.readReceipts, lastSeen ?: current.lastSeen)
            return current
        }
    }
}
