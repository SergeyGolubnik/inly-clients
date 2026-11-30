/*
 * InlyVideoSurface.kt
 * Inly Android · Кит «Sova» · Компоненты · Звонок
 *
 * Что делает: «экран» видео — на весь размер рамки показывает `View` с картинкой (видео собеседника или своя камера),
 * которую создаёт источник кадров, и, если нужно, затемняет её под текстом звонка.
 * Зачем: кит не знает про libwebrtc: `View` приходит фабрикой, а когда экран исчезает, отдаётся обратно источнику
 * (освобождение GL-поверхности). Затемнение — чтобы имя, таймер и панель читались поверх любого кадра.
 * Связи: рисует CallScreen (видео собеседника) и InlyVideoTile (своя камера); пример — InlyKitGallery.
 */

package chat.inly.messenger.designsystem.components.call

import android.content.Context
import android.graphics.Color
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.viewinterop.AndroidView
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyOpacity

/**
 * Видео на всю рамку.
 *
 * @param createView создаёт `View` картинки.
 * @param releaseView освобождает `View`, когда экран ушёл.
 * @param dimmed затемнить картинку сверху и снизу под текстом.
 */
@Composable
public fun InlyVideoSurface(
    createView: (Context) -> View,
    releaseView: (View) -> Unit,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
) {
    Box(modifier = modifier) {
        AndroidView(
            factory = createView,
            modifier = Modifier.fillMaxSize(),
            onRelease = releaseView,
        )
        if (dimmed) {
            // Затемнение к краям: под шапкой и под панелью картинка темнее.
            val scrim = InlyTheme.colors.screenBackground.copy(alpha = InlyOpacity.videoScrim)
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to scrim,
                            SCRIM_CLEAR_FROM to scrim.copy(alpha = 0f),
                            SCRIM_CLEAR_TO to scrim.copy(alpha = 0f),
                            1f to scrim,
                        ),
                    ),
                ),
            )
        }
    }
}

/** Где кончается верхнее затемнение, доля высоты. */
private const val SCRIM_CLEAR_FROM = 0.3f

/** Где начинается нижнее затемнение, доля высоты. */
private const val SCRIM_CLEAR_TO = 0.6f

@InlyPreviews
@Composable
private fun InlyVideoSurfacePreview() {
    InlyPreviewSurface {
        InlyVideoSurface(
            createView = { context -> View(context).apply { setBackgroundColor(Color.DKGRAY) } },
            releaseView = {},
            modifier = Modifier.fillMaxSize(),
            dimmed = true,
        )
    }
}
