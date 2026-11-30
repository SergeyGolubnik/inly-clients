// Медиа звонка на десктопе (C-0027 Ф4): фабрика WebRTC с системным AudioDeviceModule, камера VideoDeviceSource,
// поверхности FrameSurface. Аналог WebRtcVideoMedia (Android). Камера одна — `front` игнорируется.
package chat.inly.messenger.services.desktop.call

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.call.video.CallVideoSurface
import chat.inly.messenger.services.call.video.VideoIceConfig
import chat.inly.messenger.services.call.video.VideoMedia
import chat.inly.messenger.services.call.video.VideoPeerLink
import chat.inly.messenger.services.call.video.VideoPeerListener
import chat.inly.messenger.services.call.video.VideoMediaProvider
import dev.onvoid.webrtc.PeerConnectionFactory
import dev.onvoid.webrtc.media.MediaDevices
import dev.onvoid.webrtc.media.audio.AudioDeviceModuleBase
import dev.onvoid.webrtc.media.video.VideoDeviceSource
import dev.onvoid.webrtc.media.video.VideoTrack

internal class JavaWebRtcVideoMedia(
    private val isCaller: Boolean,
    private val audioModule: () -> AudioDeviceModuleBase?,
    private val post: (Runnable) -> Unit,
) : VideoMedia {
    private val remoteSurface = FrameSurface(mirror = false)
    private val localSurface = FrameSurface(mirror = true)
    private val camera = VideoDeviceSource()
    private var cameraOn = false
    private var preview: VideoTrack? = null
    private var factory: PeerConnectionFactory? = null
    private var link: JavaWebRtcPeerLink? = null
    private var closed = false

    override val remote: CallVideoSurface = remoteSurface
    override val local: CallVideoSurface = localSurface
    override var onRemoteFrame: (() -> Unit)? = null

    init {
        remoteSurface.onFirstFrame = { post { onRemoteFrame?.invoke() } }
    }

    override fun cameraAllowed(): Boolean = MediaDevices.getVideoCaptureDevices().isNotEmpty()

    override suspend fun startCamera(front: Boolean): Boolean {
        if (closed) return false
        val device = MediaDevices.getVideoCaptureDevices().firstOrNull() ?: return false
        return try {
            camera.setVideoCaptureDevice(device)
            camera.start()
            cameraOn = true
            if (preview == null) {
                preview = factory().createVideoTrack("inly-preview", camera).also { it.addSink(localSurface) }
            }
            true
        } catch (error: Exception) {
            AppLog.note("видео: камера не запустилась (${error.javaClass.simpleName})")
            false
        }
    }

    override fun stopCamera() {
        if (cameraOn) camera.stop()
        cameraOn = false
        localSurface.clear()
    }

    override fun routeLocal(sending: Boolean) = Unit

    override suspend fun openPeer(ice: VideoIceConfig, listener: VideoPeerListener): VideoPeerLink? {
        if (closed) return null
        return JavaWebRtcPeerLink.open(factory(), camera, ice, isCaller, listener, remoteSurface, post)?.also {
            link?.close()
            link = it
        }
    }

    override fun clearRemote() = remoteSurface.clear()

    override fun close() {
        if (closed) return
        closed = true
        stopCamera()
        preview?.removeSink(localSurface)
        preview?.dispose()
        preview = null
        link?.close()
        link = null
        camera.dispose()
        factory?.dispose()
        factory = null
        AppLog.note("видео: железо закрыто")
    }

    private fun factory(): PeerConnectionFactory = factory ?: run {
        val adm = audioModule()
        (if (adm != null) PeerConnectionFactory(adm) else PeerConnectionFactory()).also { factory = it }
    }
}

/** Видео поддерживается, если есть хоть одна камера; голос — всегда. */
internal class JavaWebRtcVideoMediaProvider(
    private val audioModule: () -> AudioDeviceModuleBase? = { null },
    private val post: (Runnable) -> Unit,
) : VideoMediaProvider {
    override val isSupported: Boolean
        get() = runCatching { MediaDevices.getVideoCaptureDevices().isNotEmpty() }.getOrDefault(false)

    override fun create(isCaller: Boolean): VideoMedia = JavaWebRtcVideoMedia(isCaller, audioModule, post)
}
