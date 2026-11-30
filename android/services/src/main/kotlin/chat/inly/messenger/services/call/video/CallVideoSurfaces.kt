/*
 * CallVideoSurfaces.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: пара экранов видео звонка — чужой и свой.
 * Зачем: экран звонка берёт оба экрана у движка одним значением.
 * Связи: создаёт VideoCallSession; читает CallViewModel.
 */

package chat.inly.messenger.services.call.video

/**
 * Экраны видео звонка: чужой и свой.
 *
 * @property remote видео собеседника.
 * @property local моя камера (превью).
 */
public class CallVideoSurfaces(public val remote: CallVideoSurface, public val local: CallVideoSurface)
