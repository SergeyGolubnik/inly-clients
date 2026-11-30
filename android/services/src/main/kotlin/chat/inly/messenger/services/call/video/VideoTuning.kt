/*
 * VideoTuning.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: числа видеозвонка — камера, ICE (таймаут по умолчанию, перезапуски), проба пути видео.
 * Зачем: одно место для чисел сессии; как на iOS (`VideoTuning.swift`, план 2026-10-17-video-calls).
 * Связи: VideoCallSession, VideoIceConfig, CameraXFrameSource.
 */

package chat.inly.messenger.services.call.video

/** Числа видеозвонка. */
internal object VideoTuning {
    /** Камера: ширина кадра. */
    const val CAMERA_WIDTH = 640

    /** Камера: высота кадра. */
    const val CAMERA_HEIGHT = 480

    /** Камера: частота кадров не выше. */
    const val CAMERA_FRAME_RATE = 30

    /** ICE: таймаут по умолчанию, секунд, если сервер не прислал `ice_timeout_s` (`ICE_TIMEOUT_S` сервера). */
    const val ICE_TIMEOUT_SECONDS = 8

    /** ICE: публичный STUN, если сервер не отдал ICE-серверы (P2P за простым NAT; дальше — реле). */
    val FALLBACK_STUN: List<String> = listOf("stun:inly.chat:3478")

    /** ICE: перезапусков после провала до молчаливого перехода на видео через реле. */
    const val ICE_RESTARTS = 1

    /** Сколько ждать после соединения ICE, мс, прежде чем читать выбранную пару кандидатов (путь видео). */
    const val PATH_PROBE_DELAY_MILLIS = 1_000L
}
