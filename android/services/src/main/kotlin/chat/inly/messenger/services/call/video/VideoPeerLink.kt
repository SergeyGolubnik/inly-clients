/*
 * VideoPeerLink.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: один peer connection звонка (только видео, `sendrecv`): предложение, ответ, кандидаты, путь.
 * Зачем: логика сессии проверяется на фейке без libwebrtc.
 * Связи: реализуют WebRtcPeerLink, StubVideoPeerLink и фейк тестов; читает VideoCallSession.
 */

package chat.inly.messenger.services.call.video

/** Один peer connection (только видео, `sendrecv`). */
internal interface VideoPeerLink {
    /** Предложение звонящего; [restart] — перезапуск ICE; `null` — не создано. */
    suspend fun createOffer(restart: Boolean): String?

    /** Принимает предложение и отдаёт ответ; `null` — не удалось. */
    suspend fun acceptOffer(sdp: String): String?

    /** Принимает ответ собеседника; `false` — не удалось. */
    suspend fun acceptAnswer(sdp: String): Boolean

    /** Кандидат ICE собеседника (до удалённого описания копится). */
    fun addCandidate(candidate: String, mid: String?, index: Int)

    /** Моя камера идёт в peer connection (`true`) или нет. */
    fun setSending(on: Boolean)

    /** Путь по выбранной паре кандидатов; `null` — пока неизвестен. */
    suspend fun path(): VideoPath?

    /** Микрофон идёт в peer connection (`true`) или тишина (выкл. микрофон, удержание). */
    fun setAudioEnabled(on: Boolean)

    /** Закрывает peer connection. */
    fun close()
}
