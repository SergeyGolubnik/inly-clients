/*
 * VideoPeerListener.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: события peer connection для видеосессии: свой кандидат ICE и состояние ICE.
 * Зачем: сессия не видит типов libwebrtc.
 * Связи: реализует VideoCallSession; вызывают WebRtcPeerLink и заглушка.
 */

package chat.inly.messenger.services.call.video

/** События peer connection. */
internal interface VideoPeerListener {
    /** Найден свой кандидат ICE: его надо отправить собеседнику. */
    fun onCandidate(candidate: String, mid: String?, index: Int)

    /** Состояние ICE изменилось. */
    fun onIceState(state: VideoIceState)
}
