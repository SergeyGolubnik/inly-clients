/*
 * GroupCallVideoProcessor.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: отбрасывает кадры камеры при потере допуска.
 * Зачем: захват может продолжаться в ожидании остановки SDK (ERR-0314).
 * Связи: GroupCallMedia, GroupCallLease.
 */

package chat.inly.messenger.services.groupcall

import io.livekit.android.room.track.video.ChainVideoProcessor
import livekit.org.webrtc.VideoFrame

/**
 * Проверка непосредственно на пути кадра в WebRTC, без очереди корутин.
 * @property valid проверка срока допуска создавшей дорожку попытки.
 */
internal class GroupCallVideoProcessor(private val valid: () -> Boolean) : ChainVideoProcessor() {
    /** Синхронно передаём разрешённый кадр без удержания ссылки. */
    override fun onFrameCaptured(frame: VideoFrame) {
        if (valid()) continueChain(frame)
    }
}
