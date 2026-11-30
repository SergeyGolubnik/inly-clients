/*
 * StubVideoMediaProvider.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: поставщик «железа» видео для режима заглушки: видео возможно, пока StubVideoSwitch не сказал, что
 * этот телефон видео не умеет; нативная libwebrtc загружается при создании «железа» (кадры — `JavaI420Buffer`).
 * Зачем: `--ez stubBackend true` — экран видеозвонка на эмуляторе без камеры и сервера.
 * Связи: создаёт ServicesGraph (граф звонков); «железо» — StubVideoMedia.
 */

package chat.inly.messenger.services.stub

import android.content.Context
import chat.inly.messenger.services.call.video.VideoMedia
import chat.inly.messenger.services.call.video.VideoMediaProvider
import chat.inly.messenger.services.call.video.webrtc.WebRtcRuntime

/** Поставщик «железа» видео-заглушки: [context] — контекст приложения. */
internal fun stubVideoProvider(context: Context): VideoMediaProvider? = object : VideoMediaProvider {
    /** Видео возможно, если сценарий не отключил его. */
    override val isSupported: Boolean
        get() = !StubVideoSwitch.unsupported

    /** Загружает libwebrtc и создаёт «железо» заглушки. */
    override fun create(isCaller: Boolean): VideoMedia {
        WebRtcRuntime.ensure(context)
        return StubVideoMedia()
    }
}
