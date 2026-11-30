/*
 * PreviewVideoSurface.kt
 * Inly Android · Общение · Превью
 *
 * Что делает: «экран» видео для превью — обычный `View` одного цвета вместо картинки камеры.
 * Зачем: превью не открывают камеру и не грузят libwebrtc (conventions §11, ERR-0012), но видеоэкран звонка должен
 * быть виден в превью.
 * Связи: пользуется CallPreviewData; интерфейс — CallVideoSurface (:services).
 */

package chat.inly.messenger.features.communication.preview

import android.content.Context
import android.view.View
import chat.inly.messenger.services.call.video.CallVideoSurface

/**
 * Экран-образец.
 *
 * @property color цвет заливки (ARGB).
 */
internal class PreviewVideoSurface(private val color: Int) : CallVideoSurface {
    /** `View` заливки. */
    override fun createView(context: Context): View = View(context).apply { setBackgroundColor(color) }

    /** Освобождать нечего. */
    override fun releaseView(view: View) = Unit
}
