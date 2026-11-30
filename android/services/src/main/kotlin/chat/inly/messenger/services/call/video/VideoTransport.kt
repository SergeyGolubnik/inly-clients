/*
 * VideoTransport.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: чем идёт видео звонка — WebRTC (P2P или TURN) или наше реле (кадры H.264 через сокет).
 * Зачем: переход на реле решает звонящий и делает молча; следующий звонок снова начинает с WebRTC (§4.10 плана
 * «Общение», ADR-0043 iOS).
 * Связи: VideoCallSession, CallVideoState, CallSignal.Video; аналог на iOS — VideoTransport.swift.
 */

package chat.inly.messenger.services.call.video

/**
 * Транспорт видео звонка.
 *
 * @property wire значение поля `transport` в сообщениях реле.
 */
public enum class VideoTransport(internal val wire: String) {
    /** WebRTC: P2P или через TURN. */
    WEBRTC("webrtc"),

    /** Наше реле: кадры `0x03`. */
    RELAY("relay"),
    ;

    /** Разбор значения реле. */
    internal companion object {
        /** Транспорт по значению [wire]; `null` — пусто или незнакомо. */
        fun fromWire(wire: String?): VideoTransport? = entries.firstOrNull { it.wire == wire }
    }
}
