/*
 * InlyMediaViewer.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: показывает фото или видео вложения на весь экран на чёрном фоне: фото — с щипком и перетаскиванием,
 * видео — с системными кнопками управления; крестик закрывает. Тёмный фон не зависит от темы.
 * Зачем: открыть вложение «как в WhatsApp» (ADR-0037 iOS); документы открывает система через ACTION_VIEW, поэтому
 * здесь только фото и видео.
 * Связи: Dialog без системной ширины, VideoView через AndroidView; рисует экран чата. Аналог на iOS —
 * InlyMediaViewer.swift.
 */

package chat.inly.messenger.designsystem.components.communication

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyReadingWindow
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Наибольшее увеличение фото. */
private const val MAX_ZOOM = 5f

/** Фото на весь экран. [closeLabel] — подпись крестика для TalkBack. */
@Composable
public fun InlyPhotoViewer(photo: ImageBitmap, closeLabel: String, onClose: () -> Unit) {
    // Масштаб и сдвиг от щипка и перетаскивания.
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val state = rememberTransformableState { _, zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, MAX_ZOOM)
        offset = if (scale > 1f) offset + pan else Offset.Zero
    }
    ViewerFrame(closeLabel, onClose) {
        Image(
            bitmap = photo,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .transformable(state)
                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
            contentScale = ContentScale.Fit,
        )
    }
}

/** Видео на весь экран по адресу [uri] файла вложения. */
@Composable
public fun InlyVideoViewer(uri: Uri, closeLabel: String, onClose: () -> Unit) {
    ViewerFrame(closeLabel, onClose) {
        AndroidView(
            factory = { context ->
                VideoView(context).apply {
                    setMediaController(MediaController(context).also { it.setAnchorView(this) })
                    setVideoURI(uri)
                    start()
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Чёрный экран с крестиком в углу и содержимым посередине. */
@Composable
private fun ViewerFrame(closeLabel: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        InlyReadingWindow {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                content()
                InlyIconButton(
                    icon = InlyIcon.CLOSE,
                    contentDescription = closeLabel,
                    onClick = onClose,
                    modifier = Modifier.align(Alignment.TopEnd).padding(InlySpacing.l),
                )
            }
        }
    }
}

@InlyPreviews
@Composable
private fun InlyPhotoViewerPreview() {
    InlyPhotoViewer(photo = ImageBitmap(PREVIEW_SIDE, PREVIEW_SIDE), closeLabel = "Close", onClose = {})
}

@InlyPreviews
@Composable
private fun InlyVideoViewerPreview() {
    InlyVideoViewer(uri = Uri.EMPTY, closeLabel = "Close", onClose = {})
}

/** Сторона заготовки кадра в превью, px. */
private const val PREVIEW_SIDE = 64
