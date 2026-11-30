/*
 * ChatViewerHost.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: показывает фото или видео вложения на весь экран: фото читается крупнее, чем в ленте, видео играет
 * из файла в папке вложений.
 * Зачем: просмотр — окно поверх чата, а не отдельный экран; закрывается крестиком и «назад».
 * Связи: ChatUiState.Viewer, ThumbnailDecoder; кит — InlyPhotoViewer, InlyVideoViewer.
 */

package chat.inly.messenger.features.communication.chat.views

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.communication.InlyPhotoViewer
import chat.inly.messenger.designsystem.components.communication.InlyVideoViewer
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.models.messages.AttachmentKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Просмотр [viewer]; [fileOf] отдаёт файл, [onClose] закрывает окно. */
@Composable
internal fun ChatViewerHost(viewer: ChatUiState.Viewer, fileOf: (String) -> File?, onClose: () -> Unit) {
    // Файл вложения.
    val file = fileOf(viewer.fileName)?.takeIf(File::exists)
    // Подпись крестика.
    val closeLabel = stringResource(R.string.common_action_close)
    if (file == null) return
    if (viewer.kind == AttachmentKind.VIDEO) {
        InlyVideoViewer(uri = Uri.fromFile(file), closeLabel = closeLabel, onClose = onClose)
    } else {
        // Крупное фото: читается в фоне, пока не готово — окна нет.
        val photo: ImageBitmap? = produceState<ImageBitmap?>(initialValue = null, file) {
            value = withContext(Dispatchers.IO) { ThumbnailDecoder.photo(file, PHOTO_SIDE)?.asImageBitmap() }
        }.value
        photo?.let { InlyPhotoViewer(photo = it, closeLabel = closeLabel, onClose = onClose) }
    }
}

/** Большая сторона фото на весь экран, пикселей. */
private const val PHOTO_SIDE = 2048

@InlyPreviews
@Composable
private fun ChatViewerHostPreview() {
    InlyPreviewSurface {
        ChatViewerHost(viewer = ChatUiState.Viewer(AttachmentKind.IMAGE, "none.jpg"), fileOf = { null }, onClose = {})
    }
}
