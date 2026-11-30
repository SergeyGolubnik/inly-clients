/*
 * WebRtcVideoMediaProvider.kt
 * Inly Android · Services · Видеозвонок · WebRTC
 *
 * Что делает: боевой поставщик «железа» видео: видеозвонок возможен, если у телефона есть камера (передняя или
 * задняя), кодек H.264 (кодер и декодер для запасного пути через реле) и нативная libwebrtc для его процессора.
 * Зачем: там, где видео невозможно, экран говорит «видео недоступно», а звонок идёт со звуком (по аналогии ADR-0026
 * iOS): камеры нет у части планшетов и ТВ, H.264 нет у редких сборок.
 * Связи: создаёт ServicesGraph; создаёт WebRtcVideoMedia.
 */

package chat.inly.messenger.services.call.video.webrtc

import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaCodecList
import android.media.MediaFormat
import chat.inly.messenger.services.call.video.VideoMedia
import chat.inly.messenger.services.call.video.VideoMediaProvider

/**
 * Поставщик «железа» на libwebrtc.
 *
 * @property context контекст приложения.
 */
internal class WebRtcVideoMediaProvider(private val context: Context) : VideoMediaProvider {
    /** Есть камера и оба кодека H.264; результат не меняется за жизнь процесса. */
    override val isSupported: Boolean by lazy {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) && hasCodec(encoder = true) &&
            hasCodec(encoder = false)
    }

    /** «Железо» нового звонка. */
    override fun create(isCaller: Boolean): VideoMedia = WebRtcVideoMedia(context, isCaller)

    /** В системе есть кодер ([encoder]) или декодер H.264. */
    private fun hasCodec(encoder: Boolean): Boolean =
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
            info.isEncoder == encoder &&
                info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
        }
}
