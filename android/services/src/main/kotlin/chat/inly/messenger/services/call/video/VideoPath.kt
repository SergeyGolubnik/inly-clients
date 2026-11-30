/*
 * VideoPath.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: путь видео звонка для статистики сервера — напрямую (p2p), через TURN Cloudflare, через coturn, через
 * TURN без провайдера или через наше реле; определяется по выбранной паре кандидатов ICE.
 * Зачем: доля путей в `calls.mjs stats` и алерт, если реле > 25 % (план 2026-10-17-video-calls, §4.10 п. 3).
 * Связи: VideoCallSession (статистика WebRTC → путь → сообщение `video_path`); аналог на iOS — VideoPath.swift.
 */

package chat.inly.messenger.services.call.video

/**
 * Путь видео звонка.
 *
 * @property wire значение поля `path` в сообщении `video_path`.
 */
internal enum class VideoPath(val wire: String) {
    /** Напрямую (host / srflx / prflx с обеих сторон). */
    P2P("p2p"),

    /** Через TURN, провайдер не определён (TURN у собеседника). */
    TURN("turn"),

    /** Через TURN Cloudflare. */
    TURN_CLOUDFLARE("turn-cloudflare"),

    /** Через coturn на нашем сервере. */
    TURN_COTURN("turn-coturn"),

    /** Через наше реле (ICE не соединился). */
    RELAY("relay"),
    ;

    /** Определение пути. */
    companion object {
        /** Путь по паре: тип своего кандидата [localType], адрес его TURN [localUrl], тип кандидата собеседника. */
        fun classify(localType: String?, localUrl: String?, remoteType: String?): VideoPath {
            if (localType == "relay") {
                // Адрес TURN своего кандидата.
                val url = localUrl.orEmpty().lowercase()
                return when {
                    url.contains("cloudflare") -> TURN_CLOUDFLARE
                    url.contains("inly.chat") -> TURN_COTURN
                    else -> TURN
                }
            }
            return if (remoteType == "relay") TURN else P2P
        }
    }
}
