/*
 * WebRtcPeerLink.kt
 * Inly Android · Services · Видеозвонок · WebRTC
 *
 * Что делает: один peer connection libwebrtc только для видео, `sendrecv`: предложение и ответ, кандидаты ICE
 * (trickle; пришедшие до удалённого описания копятся), включение своей камеры без пересогласования (трек
 * включается и выключается), путь по выбранной паре кандидатов для статистики.
 * Зачем: ядро видеосессии (VideoCallSession) не знает про libwebrtc — оно говорит с этим классом через
 * VideoPeerLink; события WebRTC приходят с его потоков и переносятся на главный поток.
 * Связи: создаёт WebRtcVideoMedia; кадры собеседника отдаёт в `remoteSink`, кадры камеры принимает методом [push].
 * Аналог на iOS — VideoCallSession+Peer.swift, VideoPeerFactory.swift.
 */

package chat.inly.messenger.services.call.video.webrtc

import android.os.Handler
import android.os.Looper
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.call.video.VideoIceConfig
import chat.inly.messenger.services.call.video.VideoIceState
import chat.inly.messenger.services.call.video.VideoPath
import chat.inly.messenger.services.call.video.VideoPeerLink
import chat.inly.messenger.services.call.video.VideoPeerListener
import kotlinx.coroutines.suspendCancellableCoroutine
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import kotlin.coroutines.resume

/**
 * Peer connection звонка.
 *
 * @param factory фабрика libwebrtc этой видеосессии.
 * @property listener события для сессии (вызываются на главном потоке).
 * @property remoteSink куда идут кадры собеседника.
 */
internal class WebRtcPeerLink private constructor(
    factory: PeerConnectionFactory,
    private val listener: VideoPeerListener,
    private val remoteSink: VideoSink,
) : VideoPeerLink {
    /** Главный поток: события WebRTC приходят с сигнального потока. */
    private val main = Handler(Looper.getMainLooper())

    /** Источник своих кадров (держится сильной ссылкой, ERR-0255 iOS). */
    private val source: VideoSource = factory.createVideoSource(false)

    /** Свой трек (сильная ссылка). */
    private val track: VideoTrack = factory.createVideoTrack(TRACK_ID, source)

    /** Источник микрофона: звук звонка — Opus в этом же peer connection (ADR-015, C-0012). */
    private val audioSource: AudioSource = factory.createAudioSource(MediaConstraints())

    /** Свой звуковой трек (сильная ссылка). */
    private val audioTrack: AudioTrack = factory.createAudioTrack(AUDIO_TRACK_ID, audioSource)

    /** Трек собеседника. */
    private var remoteTrack: VideoTrack? = null

    /** Кандидаты собеседника, пришедшие до его описания. */
    private val pending = ArrayList<IceCandidate>()

    /** Удалённое описание принято. */
    private var hasRemote = false

    /** Peer connection; `null` — закрыт. */
    private var connection: PeerConnection? = null

    /** Закрыт. */
    private var closed = false

    /** Кадр своей камеры в peer connection. */
    fun push(frame: VideoFrame) {
        if (!closed) source.capturerObserver.onFrameCaptured(frame)
    }

    /** Предложение звонящего ([restart] — перезапуск ICE). */
    override suspend fun createOffer(restart: Boolean): String? {
        // Peer connection и ограничения: перезапуск ICE — новые креды и кандидаты.
        val pc = connection ?: return null
        val constraints = MediaConstraints()
        if (restart) constraints.mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
        // Предложение сессии.
        val offer = describe(pc, offer = true, constraints) ?: return null
        return if (assign(pc, local = true, offer)) offer.description else null
    }

    /** Принимает предложение и отдаёт ответ. */
    override suspend fun acceptOffer(sdp: String): String? {
        // Peer connection.
        val pc = connection ?: return null
        if (!assign(pc, local = false, SessionDescription(SessionDescription.Type.OFFER, sdp))) return null
        markRemote(pc)
        // Трансивер из предложения — в обе стороны: моя камера может включиться позже.
        pc.transceivers.firstOrNull { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO }?.let {
            it.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
            it.sender.setTrack(track, false)
        }
        // Звук — в обе стороны с первой секунды.
        pc.transceivers.firstOrNull { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO }?.let {
            it.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
            it.sender.setTrack(audioTrack, false)
        }
        // Ответ сессии.
        val answer = describe(pc, offer = false, MediaConstraints()) ?: return null
        return if (assign(pc, local = true, answer)) answer.description else null
    }

    /** Принимает ответ собеседника. */
    override suspend fun acceptAnswer(sdp: String): Boolean {
        // Peer connection.
        val pc = connection ?: return false
        if (!assign(pc, local = false, SessionDescription(SessionDescription.Type.ANSWER, sdp))) return false
        markRemote(pc)
        return true
    }

    /** Кандидат ICE собеседника. */
    override fun addCandidate(candidate: String, mid: String?, index: Int) {
        if (candidate.isEmpty() || closed) return
        // Кандидат WebRTC; описания собеседника ещё нет — ждёт.
        val ice = IceCandidate(mid, index, candidate)
        val pc = connection
        if (hasRemote && pc != null) pc.addIceCandidate(ice) else pending.add(ice)
    }

    /** Моя камера идёт в peer connection или нет. */
    override fun setSending(on: Boolean) {
        track.setEnabled(on)
    }

    /** Путь по выбранной паре кандидатов. */
    override suspend fun path(): VideoPath? {
        // Peer connection.
        val pc = connection ?: return null
        return suspendCancellableCoroutine { continuation ->
            pc.getStats { report ->
                // Записи отчёта по id и выбранная пара.
                val stats = report.statsMap
                val transport = stats.values.firstOrNull { it.type == "transport" }
                val pair = (transport?.members?.get("selectedCandidatePairId") as? String)?.let(stats::get)
                    ?: stats.values.firstOrNull {
                        it.type == "candidate-pair" && it.members["nominated"] == true &&
                            it.members["state"] == "succeeded"
                    }
                val local = (pair?.members?.get("localCandidateId") as? String)?.let(stats::get)
                val remote = (pair?.members?.get("remoteCandidateId") as? String)?.let(stats::get)
                continuation.resume(
                    pair?.let {
                        VideoPath.classify(
                            localType = local?.members?.get("candidateType") as? String,
                            localUrl = local?.members?.get("url") as? String,
                            remoteType = remote?.members?.get("candidateType") as? String,
                        )
                    },
                )
            }
        }
    }

    /** Микрофон в peer connection: выкл. — тишина собеседнику без пересогласования. */
    override fun setAudioEnabled(on: Boolean) {
        if (!closed) audioTrack.setEnabled(on)
    }

    /** Закрывает peer connection и освобождает треки. */
    override fun close() {
        if (closed) return
        closed = true
        remoteTrack?.removeSink(remoteSink)
        remoteTrack = null
        connection?.close()
        connection?.dispose()
        connection = null
        track.dispose()
        source.dispose()
        audioTrack.dispose()
        audioSource.dispose()
        pending.clear()
    }

    /** Удалённое описание принято: накопленные кандидаты уходят в peer connection. */
    private fun markRemote(pc: PeerConnection) {
        hasRemote = true
        pending.forEach(pc::addIceCandidate)
        pending.clear()
    }

    /** Создаёт предложение или ответ; `null` — не удалось. */
    private suspend fun describe(
        pc: PeerConnection,
        offer: Boolean,
        constraints: MediaConstraints,
    ): SessionDescription? =
        suspendCancellableCoroutine { continuation ->
            // Приёмник результата SDP.
            val observer = object : SdpObserver {
                /** Описание создано. */
                override fun onCreateSuccess(sdp: SessionDescription) = continuation.resume(sdp)

                /** Описание не создано. */
                override fun onCreateFailure(error: String?) {
                    AppLog.note("видео: описание не создано ($error)")
                    continuation.resume(null)
                }

                /** Не используется при создании. */
                override fun onSetSuccess() = Unit

                /** Не используется при создании. */
                override fun onSetFailure(error: String?) = Unit
            }
            if (offer) pc.createOffer(observer, constraints) else pc.createAnswer(observer, constraints)
        }

    /** Применяет описание ([local] — своё); `false` — отказ. */
    private suspend fun assign(pc: PeerConnection, local: Boolean, sdp: SessionDescription): Boolean =
        suspendCancellableCoroutine { continuation ->
            // Приёмник результата SDP.
            val observer = object : SdpObserver {
                /** Не используется при применении. */
                override fun onCreateSuccess(sdp: SessionDescription) = Unit

                /** Не используется при применении. */
                override fun onCreateFailure(error: String?) = Unit

                /** Описание применено. */
                override fun onSetSuccess() = continuation.resume(true)

                /** Описание отвергнуто. */
                override fun onSetFailure(error: String?) {
                    AppLog.note("видео: описание не применено ($error)")
                    continuation.resume(false)
                }
            }
            if (local) pc.setLocalDescription(observer, sdp) else pc.setRemoteDescription(observer, sdp)
        }

    /** События peer connection: переносятся на главный поток. */
    @Suppress("TooManyFunctions") // PeerConnection.Observer обязывает реализовать все методы
    private val observer = object : PeerConnection.Observer {
        /** Свой кандидат — собеседнику. */
        override fun onIceCandidate(candidate: IceCandidate) {
            main.post { if (!closed) listener.onCandidate(candidate.sdp, candidate.sdpMid, candidate.sdpMLineIndex) }
        }

        /** Состояние ICE → событие сессии. */
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
            // Состояние ICE для видеосессии.
            val mapped = when (state) {
                PeerConnection.IceConnectionState.CONNECTED, PeerConnection.IceConnectionState.COMPLETED ->
                    VideoIceState.CONNECTED
                PeerConnection.IceConnectionState.FAILED -> VideoIceState.FAILED
                PeerConnection.IceConnectionState.DISCONNECTED -> VideoIceState.DISCONNECTED
                else -> null
            }
            if (mapped != null) main.post { if (!closed) listener.onIceState(mapped) }
        }

        /** Пришёл трек собеседника: кадры идут на его экран. */
        override fun onTrack(transceiver: RtpTransceiver) {
            (transceiver.receiver.track() as? VideoTrack)?.let { incoming ->
                remoteTrack?.removeSink(remoteSink)
                remoteTrack = incoming
                incoming.addSink(remoteSink)
            }
        }

        /** Не используются. */
        override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit

        /** Не используется. */
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit

        /** Не используется. */
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit

        /** Не используется. */
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit

        /** Не используется (Unified Plan: треки — через onTrack). */
        override fun onAddStream(stream: MediaStream) = Unit

        /** Не используется. */
        override fun onRemoveStream(stream: MediaStream) = Unit

        /** Не используется. */
        override fun onDataChannel(channel: org.webrtc.DataChannel) = Unit

        /** Не используется: согласование ведёт звонящий сам. */
        override fun onRenegotiationNeeded() = Unit

        /** Не используется. */
        override fun onAddTrack(receiver: RtpReceiver, streams: Array<out MediaStream>) = Unit
    }

    /** Создание. */
    companion object {
        /** Имя своего трека. */
        private const val TRACK_ID = "inly-video"

        /** Имя своего звукового трека. */
        private const val AUDIO_TRACK_ID = "inly-audio"

        /** Идентификатор потока. */
        private const val STREAM_ID = "inly"

        /** Новый peer connection по [ice]; `null` — не создан. */
        fun open(
            factory: PeerConnectionFactory,
            ice: VideoIceConfig,
            isCaller: Boolean,
            listener: VideoPeerListener,
            remoteSink: VideoSink,
        ): WebRtcPeerLink? {
            // Peer connection звонка.
            val link = WebRtcPeerLink(factory, listener, remoteSink)
            // Настройки: Unified Plan, один транспорт, смена сети — новые кандидаты без нового звонка.
            val config = PeerConnection.RTCConfiguration(
                ice.servers.map { server ->
                    PeerConnection.IceServer.builder(server.urls)
                        .setUsername(server.username.orEmpty())
                        .setPassword(server.credential.orEmpty())
                        .createIceServer()
                },
            ).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
                rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            }
            val pc = factory.createPeerConnection(config, link.observer) ?: run {
                link.close()
                return null
            }
            link.connection = pc
            if (isCaller) {
                // Звук первым (m-line 0): голос в обе стороны.
                pc.addTransceiver(
                    link.audioTrack,
                    RtpTransceiver.RtpTransceiverInit(
                        RtpTransceiver.RtpTransceiverDirection.SEND_RECV,
                        listOf(STREAM_ID),
                    ),
                )
                // Видео в обе стороны: моя камера может быть выключена, а собеседника — нет.
                pc.addTransceiver(
                    link.track,
                    RtpTransceiver.RtpTransceiverInit(
                        RtpTransceiver.RtpTransceiverDirection.SEND_RECV,
                        listOf(STREAM_ID),
                    ),
                )
            }
            link.track.setEnabled(false)
            return link
        }
    }
}
