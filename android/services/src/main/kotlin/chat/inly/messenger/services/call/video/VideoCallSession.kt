/*
 * VideoCallSession.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: видео идущего звонка. Один peer connection на звонок, только видео, `sendrecv`; создаётся, когда кто-то
 * из двоих впервые включил камеру; предложение всегда делает звонящий (гость браузера — всегда вызываемый). Камера
 * вкл/выкл — без пересогласования, собеседник узнаёт из `video { on }`. Если ICE не соединился за таймаут сервера
 * (после одного перезапуска), видео не соединилось, а звук идёт (ADR-015).
 * Зачем: видео не должно ронять звонок (ADR-0042/0043 iOS): любой провал — «видео не соединилось», звук идёт.
 * Связи: VideoMedia (камера, peer connection), VideoCallContext (команды сигналинга); создаёт CallEngineVideo. Аналог
 * на iOS — VideoCallSession.swift (+Peer).
 */

package chat.inly.messenger.services.call.video

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.call.CallCommand
import chat.inly.messenger.services.call.CallSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Видеосессия звонка.
 *
 * @property context связь со звонком.
 * @property media камера, peer connection, экраны.
 * @property scope область корутин звонка (главный диспетчер).
 */
@Suppress("TooManyFunctions") // шаги согласования и камеры делят одно состояние: разнести их — значит разорвать его
internal class VideoCallSession(
    private val context: VideoCallContext,
    private val media: VideoMedia,
    private val scope: CoroutineScope,
) : VideoPeerListener {
    /** Изменяемое состояние видео. */
    private val mutable = MutableStateFlow(CallVideoState(available = true))

    /** Состояние видео. */
    val state: StateFlow<CallVideoState> = mutable.asStateFlow()

    /** Экраны видео для UI. */
    val surfaces: CallVideoSurfaces = CallVideoSurfaces(media.remote, media.local)

    /** Peer connection; `null` — ещё не создан (или ушли на реле). */
    private var peer: VideoPeerLink? = null

    /** ICE-серверы звонка (по первому запросу). */
    private var ice: VideoIceConfig? = null

    /** ICE соединён. */
    private var iceConnected = false

    /** Перезапусков ICE уже было. */
    private var restarts = 0

    /** Идёт согласование (предложение не пересекается с предложением). */
    private var negotiating = false

    /** Таймер ожидания ICE. */
    private var iceWatch: Job? = null

    /** Включение или выключение камеры в работе. */
    private var cameraJob: Job? = null

    /** Камера выключена из-за ухода в фон: вернуть при возвращении. */
    private var pausedInBackground = false

    /** Сессия закрыта. */
    private var closed = false

    /** Кандидаты собеседника, пришедшие до создания peer connection (пока грузятся ICE-серверы). */
    private val earlyCandidates = ArrayList<CallSignal.Ice>()

    /** Микрофон в peer connection (выкл. микрофон и удержание — тишина). */
    private var audioOn = true

    init {
        media.onRemoteFrame = {
            update { it.copy(hasPeerVideo = true) }
            AppLog.note("видео: кадры собеседника пошли (${mutable.value.transport.wire})")
        }
    }

    /** Разговор начался: звонящий сразу предлагает peer connection — голос идёт в нём (ADR-015, C-0012). */
    fun start() {
        if (closed || !context.isCaller) return
        scope.launch { offer(false) }
    }

    /** Микрофон: выкл. микрофон или удержание — собеседнику тишина. */
    fun setMicrophone(on: Boolean) {
        audioOn = on
        peer?.setAudioEnabled(on)
    }

    /** Включить или выключить свою камеру. */
    fun setCamera(on: Boolean) {
        pausedInBackground = false
        if (on == mutable.value.cameraOn || closed) return
        cameraJob?.cancel()
        cameraJob = scope.launch { applyCamera(on) }
    }

    /** Сервер выключил видео (`video_off`): кнопка пропадает, камера выключается, звонок идёт со звуком. */
    fun markUnavailable() {
        if (closed) return
        AppLog.note("видео: сервер выключил видео — звонок со звуком")
        cameraJob?.cancel()
        cameraJob = scope.launch {
            if (mutable.value.cameraOn) applyCamera(false)
            closePeer()
            update { it.copy(available = false, unavailable = true) }
        }
    }

    /** Камеру не дали: запрет сохраняется в состоянии, камера не включается. */
    fun cameraDenied() {
        update { it.copy(cameraDenied = true) }
    }

    /** Переключить фронтальную и основную камеру. */
    fun switchCamera() {
        update { it.copy(usesFrontCamera = !it.usesFrontCamera) }
        if (!mutable.value.cameraOn) return
        cameraJob?.cancel()
        cameraJob = scope.launch {
            media.stopCamera()
            // Камера открылась; нет — видео выключается, собеседнику уходит `video { on: false }`.
            if (media.startCamera(mutable.value.usesFrontCamera)) {
                AppLog.note("видео: камера ${if (mutable.value.usesFrontCamera) "фронтальная" else "основная"}")
            } else {
                applyCamera(false)
            }
        }
    }

    /** Приложение ушло в фон ([foreground] `false`) или вернулось: камера в фоне выключается, звонок идёт. */
    fun appForeground(foreground: Boolean) {
        if (!foreground && mutable.value.cameraOn) {
            AppLog.note("видео: приложение в фоне — камера выключена, звонок идёт")
            cameraJob?.cancel()
            cameraJob = scope.launch { applyCamera(false) }
            pausedInBackground = true
        } else if (foreground && pausedInBackground) {
            setCamera(true)
        }
    }

    /** Сигнал видео (`video`, `sdp_offer`, `sdp_answer`, `ice`); остальные пропускаются. */
    fun handle(signal: CallSignal) {
        if (closed) return
        when (signal) {
            is CallSignal.Video -> peerCamera(signal.on)
            is CallSignal.SdpOffer -> scope.launch { answer(signal.sdp) }
            is CallSignal.SdpAnswer -> scope.launch { acceptAnswer(signal.sdp) }
            is CallSignal.Ice -> addCandidate(signal)
            else -> Unit
        }
    }

    /** Связь восстановилась после обрыва: звонящий пробует WebRTC заново. */
    fun relayRestored() {
        if (!context.isCaller || mutable.value.transport != VideoTransport.WEBRTC || peer == null) return
        if (iceConnected || closed) return
        scope.launch { offer(restart = true) }
    }

    /** Закрывает видео: камера, peer connection и экраны. */
    fun close() {
        if (closed) return
        closed = true
        cameraJob?.cancel()
        iceWatch?.cancel()
        closePeer()
        media.close()
        mutable.value = mutable.value.copy(cameraOn = false, hasPeerVideo = false)
        AppLog.note("видео: закрыто")
    }

    /** Найден свой кандидат: собеседнику. */
    override fun onCandidate(candidate: String, mid: String?, index: Int) {
        if (!closed) context.send(CallCommand.Ice(candidate, mid, index))
    }

    /** ICE изменился: соединён, провал (звонящий решает про реле) или обрыв (ждём не дольше таймаута). */
    override fun onIceState(state: VideoIceState) {
        if (closed) return
        when (state) {
            VideoIceState.CONNECTED -> iceConnected()
            VideoIceState.FAILED -> {
                iceConnected = false
                AppLog.note("видео: ICE не соединился")
                if (context.isCaller) iceFailed()
            }
            VideoIceState.DISCONNECTED -> {
                iceConnected = false
                if (context.isCaller) watchIce { iceFailed() }
            }
        }
    }

    /** ICE соединился: таймер снят, путь уходит в статистику сервера. */
    private fun iceConnected() {
        if (iceConnected) return
        iceConnected = true
        iceWatch?.cancel()
        update { it.copy(failed = false) }
        AppLog.note("видео: ICE соединён")
        scope.launch {
            delay(VideoTuning.PATH_PROBE_DELAY_MILLIS)
            // Путь по выбранной паре; пока неизвестен — в статистику не пишем.
            val path = peer?.path() ?: return@launch
            context.send(CallCommand.VideoPath(path.wire))
            AppLog.note("видео: путь ${path.wire}")
        }
    }

    /** Применяет включение или выключение камеры. */
    private suspend fun applyCamera(on: Boolean) {
        if (on) {
            if (!media.cameraAllowed()) {
                update { it.copy(cameraDenied = true) }
                AppLog.note("видео: камера запрещена")
                return
            }
            update { it.copy(cameraDenied = false) }
            if (!media.startCamera(mutable.value.usesFrontCamera) || closed) {
                media.stopCamera()
                AppLog.note("видео: камера не запустилась")
                return
            }
            update { it.copy(cameraOn = true) }
            context.cameraStarted()
            AppLog.note("видео: камера включена (${mutable.value.transport.wire})")
            routeLocal()
            announce()
            if (mutable.value.transport == VideoTransport.WEBRTC && context.isCaller && peer == null) offer(false)
        } else {
            update { it.copy(cameraOn = false) }
            routeLocal()
            media.stopCamera()
            AppLog.note("видео: камера выключена")
            announce()
        }
    }

    /** Камера собеседника включилась или выключилась. */
    private fun peerCamera(on: Boolean) {
        update { it.copy(peerCameraOn = on, hasPeerVideo = it.hasPeerVideo && on) }
        if (!on) media.clearRemote()
        // Звонящий начинает согласование, когда у собеседника появилась камера; peer connection один на звонок.
        val needsOffer = context.isCaller && peer == null
        if (on && isWebRtc && needsOffer) scope.launch { offer(false) }
    }

    /** Говорит собеседнику о моей камере; транспорт называет только звонящий. */
    private fun announce() {
        context.send(
            CallCommand.Video(
                on = mutable.value.cameraOn,
                transport = if (context.isCaller) mutable.value.transport.wire else null,
            ),
        )
    }

    /** Направляет кадры камеры по транспорту. */
    private fun routeLocal() {
        // Камера включена и видео идёт по WebRTC.
        val on = mutable.value.cameraOn
        val webrtc = mutable.value.transport == VideoTransport.WEBRTC
        media.routeLocal(sending = on && webrtc)
        peer?.setSending(on)
    }

    /** Предложение звонящего ([restart] — перезапуск ICE). */
    private suspend fun offer(restart: Boolean) {
        if (!context.isCaller || !isWebRtc || negotiating) return
        if (closed) return
        negotiating = true
        try {
            // Peer connection; не создался — сразу реле.
            val link = openPeer() ?: return enterRelay()
            // Предложение; не создалось — реле.
            val sdp = link.createOffer(restart) ?: return enterRelay()
            if (peer !== link || mutable.value.transport != VideoTransport.WEBRTC) return
            context.send(CallCommand.SdpOffer(sdp))
            AppLog.note("видео: предложение отправлено${if (restart) " (перезапуск ICE)" else ""}")
            // Первое предложение: не соединилось за таймаут — реле; перезапуск — второй провал тоже реле.
            watchIce { enterRelay() }
        } finally {
            negotiating = false
        }
    }

    /** Ответ вызываемого на предложение [sdp]. */
    private suspend fun answer(sdp: String) {
        if (context.isCaller || mutable.value.transport != VideoTransport.WEBRTC || closed) return
        // Peer connection звонка.
        val link = openPeer() ?: return
        // Ответ; не создался — видео не соединится, звук идёт.
        val reply = link.acceptOffer(sdp)
        if (reply == null) {
            AppLog.note("видео: предложение не принято")
            return
        }
        if (peer !== link) return
        routeLocal()
        context.send(CallCommand.SdpAnswer(reply))
        AppLog.note("видео: ответ отправлен")
    }

    /** Кандидат собеседника: peer connection ещё нет — в очередь, иначе сразу.
     * ERR-0019: терялись — ICE не сходился. */
    private fun addCandidate(signal: CallSignal.Ice) {
        // Peer connection, если уже создан.
        val link = peer
        if (link == null) earlyCandidates += signal else link.addCandidate(signal.candidate, signal.mid, signal.index)
    }

    /** Ответ собеседника на моё предложение. */
    private suspend fun acceptAnswer(sdp: String) {
        if (!context.isCaller || mutable.value.transport != VideoTransport.WEBRTC) return
        if (peer?.acceptAnswer(sdp) == false) AppLog.note("видео: ответ собеседника не принят")
    }

    /** Peer connection звонка (создаётся один раз). */
    private suspend fun openPeer(): VideoPeerLink? {
        peer?.let { return it }
        // ICE-серверы; сервер не отдал — публичный STUN.
        val config = ice ?: (context.iceServers() ?: VideoIceConfig.fallback()).also {
            ice = it
            AppLog.note("видео: ICE-серверов ${it.servers.size}, таймаут ${it.iceTimeoutSeconds} с")
        }
        if (peer != null || closed) return peer
        // Новый peer connection; `null` — не создан.
        val link = media.openPeer(config, this)
        if (link == null) {
            AppLog.note("видео: peer connection не создан")
        } else {
            peer = link
            link.setAudioEnabled(audioOn)
            earlyCandidates.forEach { link.addCandidate(it.candidate, it.mid, it.index) }
            earlyCandidates.clear()
            routeLocal()
        }
        return link
    }

    /** Ждёт ICE не дольше таймаута сервера; не соединился — [onTimeout]. */
    private fun watchIce(onTimeout: () -> Unit) {
        iceWatch?.cancel()
        // Таймаут ICE, секунд.
        val timeout = ice?.iceTimeoutSeconds ?: VideoTuning.ICE_TIMEOUT_SECONDS
        iceWatch = scope.launch {
            delay(timeout * MILLIS_IN_SECOND)
            if (iceConnected || mutable.value.transport != VideoTransport.WEBRTC || closed) return@launch
            AppLog.note("видео: ICE не соединился за $timeout с")
            onTimeout()
        }
    }

    /** ICE провалился: один перезапуск, затем реле. */
    private fun iceFailed() {
        if (mutable.value.transport != VideoTransport.WEBRTC || closed) return
        if (restarts < VideoTuning.ICE_RESTARTS) {
            restarts += 1
            scope.launch { offer(restart = true) }
        } else {
            enterRelay()
        }
    }

    /** ICE не соединился и после перезапуска: видео медиа нет (ADR-015) — звонок без видео, движок его завершает. */
    private fun enterRelay() {
        if (mutable.value.transport != VideoTransport.WEBRTC || closed) return
        AppLog.note("звонок: WebRTC не соединился — звука нет")
        update { it.copy(failed = true) }
        context.mediaFailed()
    }

    /** Закрывает peer connection. */
    private fun closePeer() {
        iceWatch?.cancel()
        peer?.close()
        peer = null
        earlyCandidates.clear()
        iceConnected = false
    }

    /** Видео идёт через WebRTC (а не через реле). */
    private val isWebRtc: Boolean
        get() = mutable.value.transport == VideoTransport.WEBRTC

    /** Меняет состояние. */
    private inline fun update(transform: (CallVideoState) -> CallVideoState) {
        mutable.update { transform(it) }
    }

    /** Числа сессии. */
    private companion object {
        /** Миллисекунд в секунде. */
        const val MILLIS_IN_SECOND = 1_000L
    }
}
