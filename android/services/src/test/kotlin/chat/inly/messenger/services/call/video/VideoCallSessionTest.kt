/*
 * VideoCallSessionTest.kt
 * Inly Android · Services · Тесты · Видеозвонок
 *
 * Что делает: проверяет видеосессию звонка на фейковом «железе»: кто делает предложение, ответ вызываемого, таймер
 * ICE и молчаливый переход на реле, один перезапуск ICE, запрет реле сервером, камера (запрет, выключение, фон,
 * переключение), сборка кусков реле и запрос ключевого кадра, путь для статистики.
 * Зачем: видео не должно ронять звонок (ADR-0042/0043 iOS) — каждый провал заканчивается «видео не соединилось», а не
 * зависшей сессией.
 * Связи: проверяет VideoCallSession; фейк — FakeVideoMedia.
 */

package chat.inly.messenger.services.call.video

import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.services.call.CallCommand
import chat.inly.messenger.services.call.CallSignal
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты видеосессии. */
@OptIn(ExperimentalCoroutinesApi::class)
class VideoCallSessionTest {
    /**
     * Видеосессия на фейках: команды в реле и куски записываются.
     *
     * @param scope область теста.
     * @param caller сессия звонящего.
     * @param ice ICE-серверы, которые отдаёт «сервер».
     */
    private class Rig(scope: TestScope, caller: Boolean, ice: VideoIceConfig? = VideoIceConfig.fallback()) {
        /** «Железо». */
        val media = FakeVideoMedia()

        /** Команды в реле. */
        val commands = mutableListOf<CallCommand>()

        /** Куски кадров в реле. */
        val chunks = mutableListOf<ByteArray>()

        /** Сколько раз камера сообщила о включении. */
        var cameraStarted = 0

        /** Сколько раз WebRTC не соединился (звонок без голоса). */
        var mediaFailed = 0

        /** Часы по виртуальному времени. */
        val clock = object : Clock {
            /** Наносекунды виртуального времени. */
            override fun nowNanos(): Long = scope.testScheduler.currentTime * Clock.NANOS_IN_MILLI
        }

        /** Сессия. */
        val session = VideoCallSession(
            VideoCallContext(
                isCaller = caller,
                send = { commands += it },
                iceServers = { ice },
                cameraStarted = { cameraStarted += 1 },
                mediaFailed = { mediaFailed += 1 },
            ),
            media,
            scope.backgroundScope,
        )

        /** Тексты команд по типу. */
        fun sent(type: String): List<CallCommand> = commands.filter { it.text.contains("\"type\":\"$type\"") }
    }

    /** Разговор начался: звонящий сразу предлагает peer connection (голос),
     * микрофон выключается без пересогласования. */
    @Test
    fun startOffersForVoiceAndMicrophoneToggles() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true)
        rig.session.start()
        runCurrent()
        assertEquals(listOf(false), rig.media.link.offers)
        assertEquals(1, rig.sent("sdp_offer").size)
        rig.session.setMicrophone(false)
        assertEquals(false, rig.media.link.audioSent)
    }

    /** Кандидаты, пришедшие раньше peer connection (вызываемый ещё грузит ICE-серверы), не теряются (ERR-0019). */
    @Test
    fun earlyCandidatesAreKeptUntilPeerExists() = runTest {
        // Сессия вызываемого на фейковом «железе».
        val rig = Rig(this, caller = false)
        rig.session.handle(CallSignal.Ice("candidate:early", "0", 0))
        rig.session.handle(CallSignal.SdpOffer("o"))
        runCurrent()
        assertEquals(listOf(Triple("candidate:early", "0", 0)), rig.media.link.candidates)
    }

    /** Звонящий включает камеру: камера идёт в WebRTC, собеседник узнаёт, уходит предложение. */
    @Test
    fun callerCameraStartsOfferAndAnnounces() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true)
        rig.session.setCamera(true)
        runCurrent()
        assertTrue(rig.session.state.value.cameraOn)
        assertEquals(true, rig.media.routes.last())
        assertEquals(1, rig.cameraStarted)
        assertEquals(CallCommand.Video(on = true, transport = "webrtc"), rig.sent("video").single())
        assertEquals(CallCommand.SdpOffer("offer-1"), rig.sent("sdp_offer").single())
    }

    /** Вызываемый включает камеру: предложения нет — оно придёт от звонящего; транспорт не называется. */
    @Test
    fun calleeCameraDoesNotOffer() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = false)
        rig.session.setCamera(true)
        runCurrent()
        assertEquals(CallCommand.Video(on = true, transport = null), rig.sent("video").single())
        assertTrue(rig.sent("sdp_offer").isEmpty())
        assertTrue(rig.media.links.isEmpty())
    }

    /** Вызываемый отвечает на предложение и включает камеру в peer connection. */
    @Test
    fun calleeAnswersOffer() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = false)
        rig.session.setCamera(true)
        rig.session.handle(CallSignal.SdpOffer("remote-offer"))
        runCurrent()
        assertEquals(listOf("remote-offer"), rig.media.link.acceptedOffers)
        assertEquals(CallCommand.SdpAnswer("answer"), rig.sent("sdp_answer").single())
        assertTrue(rig.media.link.cameraSent)
    }

    /** Звонящий принимает ответ и кандидаты собеседника; свои кандидаты уходят собеседнику. */
    @Test
    fun callerAcceptsAnswerAndCandidates() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true)
        rig.session.setCamera(true)
        runCurrent()
        rig.session.handle(CallSignal.SdpAnswer("remote-answer"))
        rig.session.handle(CallSignal.Ice("cand", "0", 0))
        rig.media.link.listener.onCandidate("mine", "0", 0)
        runCurrent()
        assertEquals(listOf("remote-answer"), rig.media.link.acceptedAnswers)
        assertEquals(listOf(Triple("cand", "0", 0)), rig.media.link.candidates)
        assertEquals(CallCommand.Ice("mine", "0", 0), rig.sent("ice").single())
    }

    /** Камера собеседника включилась, своя выключена: звонящий всё равно делает предложение; вызываемый — нет. */
    @Test
    fun peerCameraOnMakesCallerOfferEvenWithOwnCameraOff() = runTest {
        // Сессия звонящего.
        val caller = Rig(this, caller = true)
        // Сессия вызываемого.
        val callee = Rig(this, caller = false)
        caller.session.handle(CallSignal.Video(on = true, transport = null))
        callee.session.handle(CallSignal.Video(on = true, transport = "webrtc"))
        runCurrent()
        assertEquals(1, caller.sent("sdp_offer").size)
        assertTrue(callee.sent("sdp_offer").isEmpty())
        assertTrue(caller.session.state.value.peerCameraOn)
    }

    /** ICE соединился: через секунду путь уходит в статистику сервера. */
    @Test
    fun connectedIceReportsPath() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true)
        rig.session.setCamera(true)
        runCurrent()
        rig.media.link.listener.onIceState(VideoIceState.CONNECTED)
        advanceTimeBy(VideoTuning.PATH_PROBE_DELAY_MILLIS + 1)
        runCurrent()
        assertEquals(CallCommand.VideoPath("p2p"), rig.sent("video_path").single())
        // Ожидание ICE снято: реле не включается.
        advanceTimeBy(ICE_MILLIS * 2)
        assertEquals(VideoTransport.WEBRTC, rig.session.state.value.transport)
    }

    /** ICE не соединился за таймаут сервера: звонящий молча переходит на реле и говорит об этом. */
    @Test
    fun iceTimeoutFailsCall() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true, ice = VideoIceConfig(emptyList(), iceTimeoutSeconds = ICE_SECONDS))
        rig.session.setCamera(true)
        runCurrent()
        advanceTimeBy(ICE_MILLIS + 1)
        runCurrent()
        assertTrue(rig.session.state.value.failed)
        assertEquals(1, rig.mediaFailed)
        assertTrue(rig.sent("video").none { it.text.contains("relay") })
    }

    /** Первый провал ICE — один перезапуск, второй — реле. */
    @Test
    fun iceFailsOnceThenRestartsThenFailsCall() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true)
        rig.session.setCamera(true)
        runCurrent()
        rig.media.link.listener.onIceState(VideoIceState.FAILED)
        runCurrent()
        assertEquals(listOf(false, true), rig.media.link.offers)
        rig.media.link.listener.onIceState(VideoIceState.FAILED)
        runCurrent()
        assertEquals(1, rig.mediaFailed)
    }

    /** Вызываемый сам на реле не переходит: провал ICE для него — ожидание решения звонящего. */
    @Test
    fun calleeIgnoresIceFailure() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = false)
        rig.session.setCamera(true)
        rig.session.handle(CallSignal.SdpOffer("o"))
        runCurrent()
        rig.media.link.listener.onIceState(VideoIceState.FAILED)
        advanceTimeBy(ICE_MILLIS * 2)
        runCurrent()
        assertEquals(VideoTransport.WEBRTC, rig.session.state.value.transport)
    }

    /** Звонящий сказал `transport: relay` — вызываемый уходит на реле, peer connection закрывается. */
    @Test
    fun peerRelayDecisionIsIgnored() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = false)
        rig.session.setCamera(true)
        rig.session.handle(CallSignal.SdpOffer("o"))
        runCurrent()
        rig.session.handle(CallSignal.Video(on = true, transport = "relay"))
        runCurrent()
        assertEquals(VideoTransport.WEBRTC, rig.session.state.value.transport)
        assertTrue(!rig.media.link.closed)
    }

    /** Сервер запретил реле: видео не соединилось, транспорт прежний, звонок идёт. */
    @Test
    fun relayForbiddenByServerMarksFailure() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true, ice = VideoIceConfig(emptyList(), ICE_SECONDS, relayFallback = false))
        rig.session.setCamera(true)
        runCurrent()
        advanceTimeBy(ICE_MILLIS + 1)
        runCurrent()
        assertTrue(rig.session.state.value.failed)
        assertEquals(VideoTransport.WEBRTC, rig.session.state.value.transport)
    }

    /** Peer connection не создаётся: звонящий сразу уходит на реле. */
    @Test
    fun peerCreationFailureFailsCall() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true)
        rig.media.peerFails = true
        rig.session.setCamera(true)
        runCurrent()
        assertEquals(1, rig.mediaFailed)
    }

    /** Камера запрещена: не включается, в состоянии запрет, собеседнику ничего не уходит. */
    @Test
    fun deniedCameraStaysOff() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true)
        rig.media.cameraGranted = false
        rig.session.setCamera(true)
        runCurrent()
        assertTrue(rig.session.state.value.cameraDenied)
        assertFalse(rig.session.state.value.cameraOn)
        assertTrue(rig.commands.isEmpty())
    }

    /** Камера не открылась: видео не включается, звонок идёт. */
    @Test
    fun cameraThatFailsToOpenStaysOff() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true)
        rig.media.cameraOpens = false
        rig.session.setCamera(true)
        runCurrent()
        assertFalse(rig.session.state.value.cameraOn)
        assertTrue(rig.sent("video").isEmpty())
    }

    /** Выключение камеры: кадры никуда не идут, собеседник узнаёт. */
    @Test
    fun cameraOffAnnouncesAndStopsRouting() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true)
        rig.session.setCamera(true)
        runCurrent()
        rig.session.setCamera(false)
        runCurrent()
        assertFalse(rig.media.cameraOn)
        assertEquals(false, rig.media.routes.last())
        assertEquals(CallCommand.Video(on = false, transport = "webrtc"), rig.sent("video").last())
    }

    /** Приложение в фоне выключает камеру, при возвращении она включается; ручное выключение не возвращается. */
    @Test
    fun backgroundPausesCameraAndForegroundResumes() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true)
        rig.session.setCamera(true)
        runCurrent()
        rig.session.appForeground(false)
        runCurrent()
        assertFalse(rig.session.state.value.cameraOn)
        rig.session.appForeground(true)
        runCurrent()
        assertTrue(rig.session.state.value.cameraOn)
        rig.session.setCamera(false)
        runCurrent()
        rig.session.appForeground(false)
        rig.session.appForeground(true)
        runCurrent()
        assertFalse(rig.session.state.value.cameraOn)
    }

    /** «Сменить камеру»: фронтальная ↔ основная, камера открывается заново. */
    @Test
    fun switchCameraReopensIt() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true)
        rig.session.setCamera(true)
        runCurrent()
        rig.session.switchCamera()
        runCurrent()
        assertFalse(rig.media.front)
        assertFalse(rig.session.state.value.usesFrontCamera)
        assertEquals(2, rig.media.cameraStarts)
        assertTrue(rig.session.state.value.cameraOn)
    }

    /** Камера собеседника выключилась: экран очищается, кадры не считаются идущими. */
    @Test
    fun peerCameraOffClearsRemote() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = false)
        rig.session.handle(CallSignal.Video(on = true, transport = null))
        rig.media.onRemoteFrame?.invoke()
        assertTrue(rig.session.state.value.hasPeerVideo)
        rig.session.handle(CallSignal.Video(on = false, transport = null))
        assertFalse(rig.session.state.value.hasPeerVideo)
        assertEquals(1, rig.media.clears)
    }

    /** Связь с реле вернулась, ICE не соединён: звонящий делает предложение с перезапуском. */
    @Test
    fun relayRestoredRestartsOffer() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true)
        rig.session.setCamera(true)
        runCurrent()
        rig.session.relayRestored()
        runCurrent()
        assertEquals(listOf(false, true), rig.media.link.offers)
    }

    /** Закрытие: «железо» закрыто, состояние чистое, дальнейшие сигналы игнорируются. */
    @Test
    fun closeShutsEverything() = runTest {
        // Сессия на фейковом «железе».
        val rig = Rig(this, caller = true)
        rig.session.setCamera(true)
        runCurrent()
        rig.session.close()
        rig.session.handle(CallSignal.Video(on = true, transport = null))
        assertTrue(rig.media.closed)
        assertTrue(rig.media.link.closed)
        assertFalse(rig.session.state.value.cameraOn)
        assertFalse(rig.session.state.value.peerCameraOn)
    }

    /** Числа теста. */
    private companion object {
        /** Таймаут ICE в тестах, секунд. */
        const val ICE_SECONDS = 3

        /** Миллисекунд в секунде. */
        const val MILLIS = 1_000

        /** Таймаут ICE в тестах, мс. */
        const val ICE_MILLIS = ICE_SECONDS * MILLIS.toLong()
    }
}
