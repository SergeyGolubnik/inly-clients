// Связь WebRTC на десктопе (C-0027 Ф4): порт WebRtcPeerLink (Android, org.webrtc) на webrtc-java (dev.onvoid.webrtc).
// Логика та же: Unified Plan, MAXBUNDLE, аудио+видео трансиверы у звонящего, ICE-кандидаты до удалённого описания —
// в буфер (ERR-0019), видео выключено до setSending(true). Колбэки слушателю — через post (поток UI).
package chat.inly.messenger.services.desktop.call

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.call.video.VideoIceConfig
import chat.inly.messenger.services.call.video.VideoIceState
import chat.inly.messenger.services.call.video.VideoPath
import chat.inly.messenger.services.call.video.VideoPeerLink
import chat.inly.messenger.services.call.video.VideoPeerListener
import dev.onvoid.webrtc.CreateSessionDescriptionObserver
import dev.onvoid.webrtc.PeerConnectionFactory
import dev.onvoid.webrtc.PeerConnectionObserver
import dev.onvoid.webrtc.RTCAnswerOptions
import dev.onvoid.webrtc.RTCBundlePolicy
import dev.onvoid.webrtc.RTCConfiguration
import dev.onvoid.webrtc.RTCContinualGatheringPolicy
import dev.onvoid.webrtc.RTCIceCandidate
import dev.onvoid.webrtc.RTCIceConnectionState
import dev.onvoid.webrtc.RTCIceServer
import dev.onvoid.webrtc.RTCOfferOptions
import dev.onvoid.webrtc.RTCPeerConnection
import dev.onvoid.webrtc.RTCRtcpMuxPolicy
import dev.onvoid.webrtc.RTCRtpTransceiver
import dev.onvoid.webrtc.RTCRtpTransceiverDirection
import dev.onvoid.webrtc.RTCRtpTransceiverInit
import dev.onvoid.webrtc.RTCSdpType
import dev.onvoid.webrtc.RTCSessionDescription
import dev.onvoid.webrtc.RTCStatsType
import dev.onvoid.webrtc.SetSessionDescriptionObserver
import dev.onvoid.webrtc.media.MediaStreamTrack
import dev.onvoid.webrtc.media.audio.AudioOptions
import dev.onvoid.webrtc.media.audio.AudioTrack
import dev.onvoid.webrtc.media.audio.AudioTrackSource
import dev.onvoid.webrtc.media.video.VideoTrack
import dev.onvoid.webrtc.media.video.VideoTrackSink
import dev.onvoid.webrtc.media.video.VideoTrackSource
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

internal class JavaWebRtcPeerLink private constructor(
    factory: PeerConnectionFactory,
    videoSource: VideoTrackSource,
    private val listener: VideoPeerListener,
    private val remoteSink: VideoTrackSink,
    private val post: (Runnable) -> Unit,
) : VideoPeerLink {
    private val track: VideoTrack = factory.createVideoTrack(TRACK_ID, videoSource)
    private val audioSource: AudioTrackSource = factory.createAudioSource(
        AudioOptions().apply {
            echoCancellation = true
            noiseSuppression = true
            autoGainControl = true
            highpassFilter = true
        },
    )
    private val audioTrack: AudioTrack = factory.createAudioTrack(AUDIO_TRACK_ID, audioSource)
    private var remoteTrack: VideoTrack? = null
    private val pending = ArrayList<RTCIceCandidate>()
    private var hasRemote = false
    private var connection: RTCPeerConnection? = null

    @Volatile
    private var closed = false

    override suspend fun createOffer(restart: Boolean): String? {
        val pc = connection ?: return null
        val offer = suspendCancellableCoroutine<RTCSessionDescription?> { c ->
            pc.createOffer(RTCOfferOptions().apply { iceRestart = restart }, created(c))
        } ?: return null
        return if (assign(pc, local = true, offer)) offer.sdp else null
    }

    override suspend fun acceptOffer(sdp: String): String? {
        val pc = connection ?: return null
        if (!assign(pc, local = false, RTCSessionDescription(RTCSdpType.OFFER, sdp))) return null
        markRemote(pc)
        pc.transceivers.forEach { t ->
            when (t.receiver.track?.kind) {
                MediaStreamTrack.VIDEO_TRACK_KIND -> {
                    t.direction = RTCRtpTransceiverDirection.SEND_RECV
                    t.sender.replaceTrack(track)
                }
                MediaStreamTrack.AUDIO_TRACK_KIND -> {
                    t.direction = RTCRtpTransceiverDirection.SEND_RECV
                    t.sender.replaceTrack(audioTrack)
                }
            }
        }
        val answer = suspendCancellableCoroutine<RTCSessionDescription?> { c -> pc.createAnswer(RTCAnswerOptions(), created(c)) } ?: return null
        return if (assign(pc, local = true, answer)) answer.sdp else null
    }

    override suspend fun acceptAnswer(sdp: String): Boolean {
        val pc = connection ?: return false
        if (!assign(pc, local = false, RTCSessionDescription(RTCSdpType.ANSWER, sdp))) return false
        markRemote(pc)
        return true
    }

    override fun addCandidate(candidate: String, mid: String?, index: Int) {
        if (candidate.isEmpty() || closed) return
        val ice = RTCIceCandidate(mid, index, candidate)
        val pc = connection
        if (hasRemote && pc != null) pc.addIceCandidate(ice) else pending.add(ice)
    }

    override fun setSending(on: Boolean) {
        if (!closed) track.isEnabled = on
    }

    override suspend fun path(): VideoPath? {
        val pc = connection ?: return null
        return suspendCancellableCoroutine { c ->
            pc.getStats { report ->
                val stats = report.stats
                val transport = stats.values.firstOrNull { it.type == RTCStatsType.TRANSPORT }
                val pair = (transport?.attributes?.get("selectedCandidatePairId") as? String)?.let(stats::get)
                    ?: stats.values.firstOrNull {
                        it.type == RTCStatsType.CANDIDATE_PAIR && it.attributes["nominated"] == true &&
                            it.attributes["state"] == "succeeded"
                    }
                val local = (pair?.attributes?.get("localCandidateId") as? String)?.let(stats::get)
                val remote = (pair?.attributes?.get("remoteCandidateId") as? String)?.let(stats::get)
                c.resume(
                    pair?.let {
                        VideoPath.classify(
                            localType = local?.attributes?.get("candidateType") as? String,
                            localUrl = local?.attributes?.get("url") as? String,
                            remoteType = remote?.attributes?.get("candidateType") as? String,
                        )
                    },
                )
            }
        }
    }

    override fun setAudioEnabled(on: Boolean) {
        if (!closed) audioTrack.isEnabled = on
    }

    override fun close() {
        if (closed) return
        closed = true
        remoteTrack?.removeSink(remoteSink)
        remoteTrack = null
        connection?.close()
        connection = null
        // Треки не освобождаем вручную: на них ссылаются отправители соединения (webrtc-java бросает Error
        // «Native object was not deleted»); их освобождает фабрика в JavaWebRtcVideoMedia.close().
        track.isEnabled = false
        audioTrack.isEnabled = false
        pending.clear()
    }

    private fun markRemote(pc: RTCPeerConnection) {
        hasRemote = true
        pending.forEach(pc::addIceCandidate)
        pending.clear()
    }

    private fun created(c: kotlinx.coroutines.CancellableContinuation<RTCSessionDescription?>) =
        object : CreateSessionDescriptionObserver {
            override fun onSuccess(description: RTCSessionDescription) = c.resume(description)
            override fun onFailure(error: String?) {
                AppLog.note("видео: описание не создано ($error)")
                c.resume(null)
            }
        }

    private suspend fun assign(pc: RTCPeerConnection, local: Boolean, sdp: RTCSessionDescription): Boolean =
        suspendCancellableCoroutine { c ->
            val observer = object : SetSessionDescriptionObserver {
                override fun onSuccess() = c.resume(true)
                override fun onFailure(error: String?) {
                    AppLog.note("видео: описание не применено ($error)")
                    c.resume(false)
                }
            }
            if (local) pc.setLocalDescription(sdp, observer) else pc.setRemoteDescription(sdp, observer)
        }

    private val observer = object : PeerConnectionObserver {
        override fun onIceCandidate(candidate: RTCIceCandidate) {
            post { if (!closed) listener.onCandidate(candidate.sdp, candidate.sdpMid, candidate.sdpMLineIndex) }
        }

        override fun onIceConnectionChange(state: RTCIceConnectionState) {
            val mapped = when (state) {
                RTCIceConnectionState.CONNECTED, RTCIceConnectionState.COMPLETED -> VideoIceState.CONNECTED
                RTCIceConnectionState.FAILED -> VideoIceState.FAILED
                RTCIceConnectionState.DISCONNECTED -> VideoIceState.DISCONNECTED
                else -> null
            }
            if (mapped != null) post { if (!closed) listener.onIceState(mapped) }
        }

        override fun onTrack(transceiver: RTCRtpTransceiver) {
            (transceiver.receiver.track as? VideoTrack)?.let { incoming ->
                remoteTrack?.removeSink(remoteSink)
                remoteTrack = incoming
                incoming.addSink(remoteSink)
            }
        }
    }

    companion object {
        private const val TRACK_ID = "inly-video"
        private const val AUDIO_TRACK_ID = "inly-audio"
        private const val STREAM_ID = "inly"

        fun open(
            factory: PeerConnectionFactory,
            videoSource: VideoTrackSource,
            ice: VideoIceConfig,
            isCaller: Boolean,
            listener: VideoPeerListener,
            remoteSink: VideoTrackSink,
            post: (Runnable) -> Unit,
        ): JavaWebRtcPeerLink? {
            val link = JavaWebRtcPeerLink(factory, videoSource, listener, remoteSink, post)
            val config = RTCConfiguration().apply {
                iceServers = ice.servers.map { server ->
                    RTCIceServer().apply {
                        urls = server.urls.toMutableList()
                        username = server.username.orEmpty()
                        password = server.credential.orEmpty()
                    }
                }
                bundlePolicy = RTCBundlePolicy.MAX_BUNDLE
                rtcpMuxPolicy = RTCRtcpMuxPolicy.REQUIRE
                continualGatheringPolicy = RTCContinualGatheringPolicy.GATHER_CONTINUALLY
            }
            val pc = factory.createPeerConnection(config, link.observer) ?: run {
                link.close()
                return null
            }
            link.connection = pc
            if (isCaller) {
                val init = { RTCRtpTransceiverInit().apply { direction = RTCRtpTransceiverDirection.SEND_RECV; streamIds = listOf(STREAM_ID) } }
                pc.addTransceiver(link.audioTrack, init())
                pc.addTransceiver(link.track, init())
            }
            link.track.isEnabled = false
            return link
        }
    }
}
