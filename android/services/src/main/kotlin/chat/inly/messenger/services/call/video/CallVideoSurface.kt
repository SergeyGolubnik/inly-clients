/*
 * CallVideoSurface.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: «экран» видео — то, на что экран звонка вешает `View` с картинкой (камера собеседника или своя).
 * Зачем: UI не видит типы libwebrtc: он получает `View` и отдаёт его обратно, когда экран исчезает (аналог
 * VideoRenderTarget на iOS).
 * Связи: создают WebRtcVideoSurface и заглушка; рисует InlyVideoSurface (:designsystem); хранит CallUiState.
 */

package chat.inly.messenger.services.call.video

import android.content.Context
import android.view.View

/** Экран видео. */
public interface CallVideoSurface {
    /** Создаёт `View` картинки для [context]; кадры идут в него, пока он не отдан в [releaseView]. */
    public fun createView(context: Context): View

    /** Освобождает `View`, созданный [createView] (GL-поверхность и поток отрисовки). */
    public fun releaseView(view: View)
}
