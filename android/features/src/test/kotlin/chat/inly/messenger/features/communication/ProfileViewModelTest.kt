/*
 * ProfileViewModelTest.kt
 * Inly Android · Тесты · Общение
 *
 * Что делает: проверяет раздел «Профиль» Настроек: имя и «Показывать моё имя» сохраняются на телефоне, фото
 * выбирается и убирается, отказ загрузки показывается текстом и не стирает прежнее фото, сверка фото при появлении.
 * Зачем: фото и имя видят контакты; фото уходит на сервер только после явного выбора пользователя.
 * Связи: ProfileViewModel; фейки — FakeCommunicationPreferences, FakeAvatarService.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.profile.ProfileViewModel
import chat.inly.messenger.services.testing.FakeAvatarService
import chat.inly.messenger.services.testing.FakeCommunicationPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты ViewModel раздела «Профиль». */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    /** Данные «Общения» на телефоне. */
    private val preferences = FakeCommunicationPreferences()

    /** Фото профилей. */
    private val avatars = FakeAvatarService()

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

    /** Имя и «Показывать моё имя» уходят в хранилище телефона, инициалы считаются из имени. */
    @Test
    fun nameAndShowNameArePersisted() = runTest {
        // Дано: раздел открыт.
        val viewModel = open()

        // Когда: введено имя и выключен показ.
        viewModel.onNameChange("Анна Иванова")
        viewModel.onShowNameChange(false)
        runCurrent()

        // Тогда: состояние и хранилище совпадают.
        assertEquals("Анна Иванова", viewModel.uiState.value.name)
        assertEquals("АИ", viewModel.uiState.value.initials)
        assertFalse(viewModel.uiState.value.showName)
        assertFalse(preferences.prefs.value.showName)
    }

    /** Фото выбирается и убирается; удачно — без ошибки. */
    @Test
    fun photoCanBePickedAndRemoved() = runTest {
        // Дано: раздел открыт.
        val viewModel = open()

        // Когда: выбрана картинка.
        viewModel.onPhotoPicked(byteArrayOf(1, 2, 3))
        runCurrent()

        // Тогда: фото есть, убрать можно, ошибки нет.
        assertNotNull(viewModel.uiState.value.photo)
        assertTrue(viewModel.uiState.value.canRemovePhoto)
        assertNull(viewModel.uiState.value.error)

        // Когда: фото убрано.
        viewModel.onPhotoRemove()
        runCurrent()

        // Тогда: фото нет.
        assertNull(viewModel.uiState.value.photo)
    }

    /** Файл не прочитался или сервер отказал — текст ошибки, прежнее фото остаётся. */
    @Test
    fun failuresShowTextAndKeepPhoto() = runTest {
        // Дано: фото уже есть.
        val viewModel = open()
        viewModel.onPhotoPicked(byteArrayOf(9))
        runCurrent()
        val before = viewModel.uiState.value.photo // фото до неудачи

        // Когда: картинку не прочитать.
        viewModel.onPhotoPicked(null)
        runCurrent()

        // Тогда: ошибка «Не удалось сохранить фото».
        assertEquals(UiText.Res(R.string.communication_settings_photoFailed), viewModel.uiState.value.error)

        // Когда: сервер отказывает.
        avatars.fails = true
        viewModel.onPhotoPicked(byteArrayOf(7))
        runCurrent()

        // Тогда: ошибка есть, фото прежнее.
        assertEquals(UiText.Res(R.string.communication_settings_photoFailed), viewModel.uiState.value.error)
        assertEquals(before, viewModel.uiState.value.photo)
    }

    /** При появлении раздела своё фото сверяется с сервером. */
    @Test
    fun appearRefreshesPhoto() = runTest {
        // Когда: раздел появился.
        val viewModel = open()
        viewModel.onAppear()
        runCurrent()

        // Тогда: сверка запрошена.
        assertEquals(1, avatars.refreshCount)
    }

    /** ViewModel с подпиской на состояние. */
    private fun TestScope.open(): ProfileViewModel {
        // ViewModel под проверкой.
        val viewModel = ProfileViewModel(preferences, avatars)
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        runCurrent()
        return viewModel
    }
}
