/*
 * VideoNoteCircle.kt
 * Inly Desktop · Экран чата
 *
 * Что делает: видеокружок (C-0054, ADR-074) в ленте десктопа — круг с первым кадром, значком «играть» и длительностью;
 * касание открывает файл системным плеером; не скачан — кнопка «Скачать» под кругом (её рисует пузырь).
 * Зачем: на десктопе кружки не записываются, только показываются и проигрываются (как голосовые); первый кадр —
 * миниатюрой Quick Look (`qlmanage -t`, есть в каждой macOS), без библиотек видео в приложении; нет — круг цвета акцента.
 * Связи: рисует ChatPane.AttachmentBody, если `ChatAttachment.videoNote`; открытие — AppState.openAttachment.
 */

package chat.inly.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.loadImageBitmap
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.messages.ChatAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/** Кружок в ленте: [local] — файл на этом компьютере (`null` — не скачан), [onOpen] — открыть плеером. */
@Composable
internal fun VideoNoteCircle(attachment: ChatAttachment, local: File?, onOpen: () -> Unit) {
    val colors = InlyDesktop.colors
    // Первый кадр: читается в фоне один раз на файл.
    val frame by produceState<ImageBitmap?>(null, local?.path) {
        value = local?.let { file -> withContext(Dispatchers.IO) { firstFrame(file) } }
    }
    Box(
        modifier = Modifier
            .size(InlySize.mediaWidth)
            .clip(CircleShape)
            .background(colors.accent.copy(alpha = InlyOpacity.chipFill))
            .clickable(enabled = local != null, onClick = onOpen),
        contentAlignment = Alignment.Center,
    ) {
        frame?.let { image ->
            Image(
                bitmap = image,
                contentDescription = DesktopStrings.videoNote,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(InlySize.mediaWidth),
            )
        }
        Box(
            modifier = Modifier.size(InlySize.roundButton).background(colors.accent, InlyRadius.circle),
            contentAlignment = Alignment.Center,
        ) {
            DesktopIconImage(icon = DesktopIcon.PLAY, tint = colors.onAccent)
        }
        attachment.durationMs?.let { millis ->
            Text(
                text = durationLabel(millis),
                style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                color = colors.onAccent,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = InlySpacing.m)
                    .background(colors.textPrimary.copy(alpha = InlyOpacity.partial), InlyRadius.captureShape)
                    .padding(horizontal = InlySpacing.s, vertical = InlySpacing.xxxs),
            )
        }
    }
}

/** «0:07» из миллисекунд. */
internal fun durationLabel(millis: Int): String {
    val seconds = (millis + HALF_SECOND) / MILLIS
    return "%d:%02d".format(seconds / SECONDS_IN_MINUTE, seconds % SECONDS_IN_MINUTE)
}

/** Первый кадр видео [file] через Quick Look; не вышло (не macOS, сбой) — `null`. */
private fun firstFrame(file: File): ImageBitmap? = runCatching {
    val folder = File(System.getProperty("java.io.tmpdir"), "inly-video-notes").apply { mkdirs() }
    val thumbnail = File(folder, "${file.name}.png")
    if (!thumbnail.isFile) {
        val process = ProcessBuilder("qlmanage", "-t", "-s", THUMBNAIL_PX.toString(), "-o", folder.path, file.path)
            .redirectErrorStream(true)
            .start()
        process.inputStream.readAllBytes()
        if (!process.waitFor(QUICK_LOOK_SECONDS, TimeUnit.SECONDS)) process.destroy()
    }
    thumbnail.takeIf { it.isFile }?.inputStream()?.use(::loadImageBitmap)
}.getOrNull()

private const val THUMBNAIL_PX = 480
private const val QUICK_LOOK_SECONDS = 10L
private const val MILLIS = 1_000
private const val HALF_SECOND = 500
private const val SECONDS_IN_MINUTE = 60
