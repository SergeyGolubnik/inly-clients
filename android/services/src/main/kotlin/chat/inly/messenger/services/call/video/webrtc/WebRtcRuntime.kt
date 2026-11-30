/*
 * WebRtcRuntime.kt
 * Inly Android · Services · Видеозвонок · WebRTC
 *
 * Что делает: один раз за процесс загружает libwebrtc (`PeerConnectionFactory.initialize`) — без этого не работают ни
 * peer connection, ни выделение буферов кадров (`JavaI420Buffer`).
 * Зачем: нативная библиотека (~12 МБ на ABI) подгружается только при первом видеозвонке, а не на старте приложения;
 * звук WebRTC не трогает — в SDP нет аудио (ADR-A48).
 * Связи: пользуются WebRtcVideoMedia, StubVideoMedia (debug), MediaCodec-кодеки через I420-буферы.
 */

package chat.inly.messenger.services.call.video.webrtc

import android.content.Context
import chat.inly.messenger.core.logging.AppLog
import org.webrtc.PeerConnectionFactory

/** Загрузка libwebrtc. */
internal object WebRtcRuntime {
    /** libwebrtc загружена. */
    @Volatile
    private var ready = false

    /** Загружает libwebrtc, если ещё не загружена; `false` — нативной библиотеки для этого процессора нет. */
    @Synchronized
    fun ensure(context: Context): Boolean {
        if (ready) return true
        return try {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                    .createInitializationOptions(),
            )
            ready = true
            true
        } catch (failure: UnsatisfiedLinkError) {
            AppLog.note("видео: libwebrtc не загрузилась (${failure.javaClass.simpleName})")
            false
        } catch (failure: IllegalStateException) {
            AppLog.note("видео: libwebrtc не загрузилась (${failure.javaClass.simpleName})")
            false
        }
    }
}
