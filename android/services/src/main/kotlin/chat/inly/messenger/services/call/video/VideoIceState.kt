/*
 * VideoIceState.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: состояние ICE peer connection в терминах видеосессии.
 * Зачем: сессия не видит типов libwebrtc.
 * Связи: создаёт WebRtcPeerLink; читает VideoCallSession.
 */

package chat.inly.messenger.services.call.video

/** Состояние ICE для сессии. */
internal enum class VideoIceState {
    /** Соединились (или завершили проверку). */
    CONNECTED,

    /** Не соединились. */
    FAILED,

    /** Связь оборвалась, возможно, вернётся. */
    DISCONNECTED,
}
