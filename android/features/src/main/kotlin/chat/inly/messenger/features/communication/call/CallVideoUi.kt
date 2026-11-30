/*
 * CallVideoUi.kt
 * Inly Android · Общение · Звонок · Состояние
 *
 * Что делает: часть состояния экрана звонка про видео: можно ли включить камеру, включены ли камеры, идут ли кадры
 * собеседника, запрещена ли камера, невозможно ли видео здесь, и экраны для картинок.
 * Зачем: CallUiState не растёт сверх лимита, а видео живёт отдельным значением; экран не знает про WebRTC — только про
 * `View` из CallVideoSurface (:services).
 * Связи: строит CallViewModel из CallState.video; читают CallScreen и CallActiveView.
 */

package chat.inly.messenger.features.communication.call

import androidx.compose.runtime.Immutable
import chat.inly.messenger.services.call.video.CallVideoSurface

/**
 * Видео на экране звонка.
 *
 * @property available кнопка «Видео» показывается: видеосессия создана.
 * @property unavailable видео здесь невозможно: плашка «Видео недоступно», звонок идёт со звуком.
 * @property cameraOn моя камера включена.
 * @property peerCameraOn камера собеседника включена.
 * @property hasPeerVideo кадры собеседника идут: видео на весь экран.
 * @property cameraDenied камера запрещена: плашка с «Открыть настройки».
 * @property failed видео не соединилось: плашка, звонок идёт со звуком.
 * @property remote экран видео собеседника; `null` — видео нет.
 * @property local экран своей камеры; `null` — видео нет.
 */
@Immutable
public data class CallVideoUi(
    val available: Boolean = false,
    val unavailable: Boolean = false,
    val cameraOn: Boolean = false,
    val peerCameraOn: Boolean = false,
    val hasPeerVideo: Boolean = false,
    val cameraDenied: Boolean = false,
    val failed: Boolean = false,
    val remote: CallVideoSurface? = null,
    val local: CallVideoSurface? = null,
) {
    /** Видео собеседника на весь экран. */
    val showsRemote: Boolean
        get() = hasPeerVideo && remote != null

    /** Своя камера в углу. */
    val showsLocal: Boolean
        get() = cameraOn && local != null
}
