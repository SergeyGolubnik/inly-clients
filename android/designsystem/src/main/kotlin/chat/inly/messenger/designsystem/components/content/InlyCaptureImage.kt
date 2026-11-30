/*
 * InlyCaptureImage.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: показывает снимок камеры — не выше 220 dp, со скруглением 12, прижат к началу строки.
 * Зачем: человек видит, что именно «увидел» ассистент, в одном и том же виде.
 * Связи: снимок приходит готовым `ImageBitmap` из состояния экрана; аналог iOS — InlyCaptureImage.swift.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize

/** Снимок камеры. `contentDescription` — подпись TalkBack из строк. */
@Composable
public fun InlyCaptureImage(bitmap: ImageBitmap, contentDescription: String?, modifier: Modifier = Modifier) {
    Image(
        bitmap = bitmap,
        contentDescription = contentDescription,
        modifier = modifier
            .heightIn(max = InlySize.captureMaxHeight)
            .clip(InlyRadius.captureShape),
        contentScale = ContentScale.Fit,
    )
}

@InlyPreviews
@Composable
private fun InlyCaptureImagePreview() {
    // Цвет образца: снимка в превью нет, рисуется закрашенный кадр.
    val sample = InlyTheme.colors.languageOther
    // Кадр 4:3, закрашенный одним цветом.
    val bitmap = remember(sample) {
        ImageBitmap(width = 320, height = 240).also { image ->
            Canvas(image).drawCircle(Offset(160f, 120f), radius = 400f, paint = Paint().apply { color = sample })
        }
    }
    InlyPreviewSurface {
        InlyCaptureImage(bitmap = bitmap, contentDescription = stringResource(R.string.chat_attach_kindPhoto))
    }
}
