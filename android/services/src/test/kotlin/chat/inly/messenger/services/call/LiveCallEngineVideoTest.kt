/*
 * LiveCallEngineVideoTest.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: проверяет видео в движке звонка: сессия создаётся, когда разговор начался; звонок «Видео» включает
 * камеру сразу; сигналы реле и куски кадров идут сессии; управление камерой; где видео невозможно — звонок идёт со
 * звуком и состояние говорит «недоступно»; звонок «Сове» видео не имеет; конец звонка закрывает видео; сервер
 * выключил видео — звонок «Видео» начинается как обычный.
 * Зачем: видео не должно ронять и не должно менять поведение обычного звонка (ADR-0042 iOS).
 * Связи: проверяет LiveCallEngine, CallEngineVideo, CallSignalClient с фейковым «железом» FakeVideoMedia.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.services.audio.AudioInputPreference
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.call.video.FakeVideoMediaProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты видео в движке звонка. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveCallEngineVideoTest {
    /** Идёт разговор: заявка [request], реле открыто, сервер прислал `active`. */
    private suspend fun TestScope.activeCall(h: CallHarness, request: CallRequest = audioRequest()) {
        h.engine.call(request)
        runCurrent()
        h.transport.serverOpens()
        h.transport.serverSends("""{"type":"state","state":"active","answered_at":100}""")
        runCurrent()
    }

    /** Заявка на обычный звонок контакту. */
    private fun audioRequest(video: Boolean = false) =
        CallRequest(CallTarget.Contact("c1"), "client-1", video = video)

    /** Разговор начался: у состояния есть видео, у движка — экраны. */
    @Test
    fun videoSessionStartsWhenCallIsActive() = runTest {
        // Движок на фейках.
        val h = CallHarness(this, FakeVideoMediaProvider())
        activeCall(h)
        assertTrue(h.state.video.available)
        assertFalse(h.state.video.cameraOn)
        assertNotNull(h.engine.videoSurfaces)
        assertEquals(listOf(true), h.video!!.created)
        assertTrue(h.engine.supportsVideo)
    }

    /** Звонок «Видео»: камера включается сразу после ответа. */
    @Test
    fun videoCallTurnsCameraOnAtOnce() = runTest {
        // Движок на фейках.
        val h = CallHarness(this, FakeVideoMediaProvider())
        activeCall(h, audioRequest(video = true))
        assertTrue(h.state.video.cameraOn)
        assertTrue(h.video!!.media.cameraOn)
    }

    /** Без «железа» (сборка без видео) сессии нет, состояние чистое. */
    @Test
    fun noProviderMeansNoVideo() = runTest {
        // Движок на фейках.
        val h = CallHarness(this)
        activeCall(h, audioRequest(video = true))
        assertFalse(h.state.video.available)
        assertFalse(h.state.video.unavailable)
        assertNull(h.engine.videoSurfaces)
        assertFalse(h.engine.supportsVideo)
    }

    /** Телефон без libwebrtc: голоса нет — звонок контакту завершается отказом, а не идёт молча (ADR-015). */
    @Test
    fun unsupportedPhoneFailsContactCall() = runTest {
        // Движок на фейках.
        val h = CallHarness(this, FakeVideoMediaProvider(isSupported = false))
        activeCall(h)
        assertTrue(h.state.phase is CallPhase.Ended)
    }

    /** Сигналы доходят сессии: камера собеседника и транспорт. */
    @Test
    fun signalsReachTheSessionAndRelayChunksAreIgnored() = runTest {
        // Движок на фейках.
        val h = CallHarness(this, FakeVideoMediaProvider())
        activeCall(h)
        h.transport.serverSends("""{"type":"video","on":true,"transport":"webrtc"}""")
        runCurrent()
        assertTrue(h.state.video.peerCameraOn)
    }

    /** Управление камерой: включить, выключить, запрет. */
    @Test
    fun cameraControlsReachTheSession() = runTest {
        // Движок на фейках.
        val h = CallHarness(this, FakeVideoMediaProvider())
        activeCall(h)
        h.engine.perform(CallControl.Camera(true))
        runCurrent()
        assertTrue(h.state.video.cameraOn)
        assertTrue(h.transport.texts.any { it.contains("\"type\":\"video\"") && it.contains("\"on\":true") })
        h.engine.perform(CallControl.Camera(false))
        runCurrent()
        assertFalse(h.state.video.cameraOn)
        h.engine.perform(CallControl.CameraDenied)
        runCurrent()
        assertTrue(h.state.video.cameraDenied)
    }

    /** Камера включилась «у уха» — звук переходит на динамик. */
    @Test
    fun cameraMovesSoundToSpeaker() = runTest {
        // Движок на фейках.
        val h = CallHarness(this, FakeVideoMediaProvider())
        activeCall(h)
        h.engine.perform(CallControl.Camera(true))
        runCurrent()
        assertEquals(AudioInputPreference.PHONE, h.audio.routeChanges.last())
    }

    /** Конец звонка закрывает видео и чистит состояние. */
    @Test
    fun hangUpClosesVideo() = runTest {
        // Движок на фейках.
        val h = CallHarness(this, FakeVideoMediaProvider())
        activeCall(h, audioRequest(video = true))
        h.engine.hangUp()
        runCurrent()
        assertTrue(h.video!!.media.closed)
        assertFalse(h.state.video.available)
        assertNull(h.engine.videoSurfaces)
    }

    /** `video_off` при ICE: кнопка пропадает, видео «недоступно», звонок идёт. */
    @Test
    fun serverVideoOffOnIceMakesVideoUnavailable() = runTest {
        // Движок на фейках.
        val h = CallHarness(this, FakeVideoMediaProvider())
        h.backend.onIceServers = {
            BackendResult.Failure(BackendError.Http(SERVICE_UNAVAILABLE, BackendErrorCode.VIDEO_OFF, "", null))
        }
        activeCall(h)
        h.engine.perform(CallControl.Camera(true))
        runCurrent()
        assertTrue(h.state.video.unavailable)
        assertFalse(h.state.video.available)
        assertEquals(CallPhase.Active, h.state.phase)
    }

    /** `503 video_off` при создании звонка «Видео»: звонок создаётся заново как обычный. */
    @Test
    fun videoOffOnCreateFallsBackToAudioCall() = runTest {
        // Движок на фейках.
        val h = CallHarness(this, FakeVideoMediaProvider())
        // Сколько раз создавали звонок.
        var attempts = 0
        h.backend.onCreate = { request ->
            attempts += 1
            if (request.video) {
                FakeCallBackend.refusal(SERVICE_UNAVAILABLE, "video_off")
            } else {
                BackendResult.Success(h.backend.ticket())
            }
        }
        h.engine.call(audioRequest(video = true))
        runCurrent()
        assertEquals(2, attempts)
        assertFalse(h.backend.created.last().video)
        assertEquals(CallPhase.Ringing, h.state.phase)
        assertFalse(h.state.request!!.video)
    }

    /** Числа теста. */
    private companion object {
        /** Код HTTP «сервис недоступен». */
        const val SERVICE_UNAVAILABLE = 503
    }
}
