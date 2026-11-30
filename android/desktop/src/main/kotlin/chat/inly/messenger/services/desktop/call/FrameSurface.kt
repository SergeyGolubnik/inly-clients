// Поверхность видео десктопа (C-0027 Ф4): кадр WebRTC (I420) → BufferedImage для экрана звонка.
package chat.inly.messenger.services.desktop.call

import chat.inly.messenger.services.call.video.CallVideoSurface
import dev.onvoid.webrtc.media.video.VideoFrame
import dev.onvoid.webrtc.media.video.VideoTrackSink
import java.awt.image.BufferedImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class FrameSurface(override val mirror: Boolean) : CallVideoSurface, VideoTrackSink {
    private val mutable = MutableStateFlow<BufferedImage?>(null)
    override val frame: StateFlow<BufferedImage?> = mutable

    /** Вызывается на потоке WebRTC; в Swing попадает через StateFlow. */
    var onFirstFrame: (() -> Unit)? = null

    override fun onVideoFrame(frame: VideoFrame) {
        val i420 = frame.buffer.toI420()
        try {
            val first = mutable.value == null
            mutable.value = I420Image.toImage(i420, frame.rotation)
            if (first) onFirstFrame?.invoke()
        } finally {
            i420.release()
        }
    }

    fun clear() {
        mutable.value = null
    }
}
