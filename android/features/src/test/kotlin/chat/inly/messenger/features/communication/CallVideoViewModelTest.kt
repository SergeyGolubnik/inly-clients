/*
 * CallVideoViewModelTest.kt
 * Inly Android · Общение · Тесты · Видеозвонок
 *
 * Что делает: проверяет видео на экране звонка: кнопка и экраны, видео собеседника на весь экран, «Подключаем видео…»,
 * плашки (камера запрещена, видео недоступно, не соединилось), намерения камеры идут движку.
 * Зачем: экран не знает про WebRTC — только про состояние CallVideoState и экраны CallVideoSurface (блок G).
 * Связи: проверяет CallViewModel с FakeCallService.
 */

package chat.inly.messenger.features.communication

import android.content.Context
import android.view.View
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.features.communication.call.CallViewModel
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.models.call.CallRole
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.services.call.CallControl
import chat.inly.messenger.services.call.CallState
import chat.inly.messenger.services.call.video.CallVideoState
import chat.inly.messenger.services.call.video.CallVideoSurface
import chat.inly.messenger.services.call.video.CallVideoSurfaces
import chat.inly.messenger.services.testing.FakeAvatarService
import chat.inly.messenger.services.testing.FakeCallService
import chat.inly.messenger.services.testing.FakeCommunicationPreferences
import chat.inly.messenger.services.testing.FakeCommunicationService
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты видео на экране звонка. */
@OptIn(ExperimentalCoroutinesApi::class)
class CallVideoViewModelTest {
    /** Экран видео-пустышка: в тестах `View` не создаётся. */
    private object StubSurface : CallVideoSurface {
        /** `View` в юнит-тесте не нужен. */
        override fun createView(context: Context): View = error("в тестах экран не создаётся")

        /** Освобождать нечего. */
        override fun releaseView(view: View) = Unit
    }

    /** Звонки: состояние задаёт тест. */
    private val calls = FakeCallService()

    /** Часы экрана. */
    private val clock = object : Clock {
        /** Время стоит. */
        override fun nowNanos(): Long = 0L
    }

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

    /** Исходящий звонок контакту. */
    private fun outgoing(phase: CallPhase, extra: (CallState) -> CallState = { it }): CallState = extra(
        CallState(
            phase = phase,
            role = CallRole.CALLER,
            serial = 1,
            request = CallRequest(CallTarget.Contact("c1"), "id"),
            peerContactId = "c1",
        ),
    )

    /** ViewModel с подпиской на состояние. */
    private fun TestScope.collect(): CallViewModel {
        // ViewModel под проверкой.
        val viewModel = CallViewModel(
            calls,
            FakeCommunicationService(),
            FakeCommunicationPreferences(),
            FakeAvatarService(),
            clock,
        )
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        runCurrent()
        return viewModel
    }

    /** Сессия создана: кнопка «Видео»; экраны — из сервиса; кадры собеседника — видео на весь экран. */
    @Test
    fun videoStateReachesTheScreen() = runTest {
        // Дано: идёт разговор с видеосессией, собеседник включил камеру, кадры идут.
        val surfaces = CallVideoSurfaces(StubSurface, StubSurface)
        calls.videoSurfaces = surfaces
        calls.mutableState.value = outgoing(CallPhase.Active) {
            it.copy(
                answeredAtMillis = 0L,
                video = CallVideoState(available = true, cameraOn = true, peerCameraOn = true, hasPeerVideo = true),
            )
        }
        // ViewModel под проверкой.
        val viewModel = collect()
        // Видео экрана звонка.
        val video = viewModel.uiState.value.video
        assertTrue(video.available)
        assertTrue(video.showsRemote)
        assertTrue(video.showsLocal)
        assertEquals(surfaces.remote, video.remote)
    }

    /** Камера собеседника включена, кадров ещё нет: под именем «Подключаем видео…». */
    @Test
    fun peerCameraWithoutFramesShowsConnecting() = runTest {
        calls.mutableState.value = outgoing(CallPhase.Active) {
            it.copy(answeredAtMillis = 0L, video = CallVideoState(available = true, peerCameraOn = true))
        }
        // ViewModel под проверкой.
        val viewModel = collect()
        assertEquals(UiText.Res(R.string.call_video_connecting), viewModel.uiState.value.status)
        assertFalse(viewModel.uiState.value.video.showsRemote)
    }

    /** Плашки видео: камера запрещена, недоступно, не соединилось. */
    @Test
    fun videoBannersComeFromState() = runTest {
        calls.mutableState.value = outgoing(CallPhase.Active) {
            it.copy(
                answeredAtMillis = 0L,
                video = CallVideoState(available = true, cameraDenied = true, unavailable = true, failed = true),
            )
        }
        // Видео экрана звонка.
        val video = collect().uiState.value.video
        assertTrue(video.cameraDenied)
        assertTrue(video.unavailable)
        assertTrue(video.failed)
    }

    /** Намерения камеры идут движку: «Видео» переключает, «Сменить камеру», запрет, фон. */
    @Test
    fun cameraIntentsReachTheCallService() = runTest {
        calls.mutableState.value = outgoing(CallPhase.Active) { it.copy(answeredAtMillis = 0L) }
        // ViewModel под проверкой.
        val viewModel = collect()
        viewModel.onToggleCamera()
        calls.mutableState.value = calls.mutableState.value.copy(
            video = CallVideoState(available = true, cameraOn = true),
        )
        viewModel.onToggleCamera()
        viewModel.onSwitchCamera()
        viewModel.onCameraDenied()
        viewModel.onForeground(false)
        assertEquals(
            listOf(
                CallControl.Camera(true),
                CallControl.Camera(false),
                CallControl.SwitchCamera,
                CallControl.CameraDenied,
                CallControl.AppForeground(false),
            ),
            calls.controls,
        )
    }
}
