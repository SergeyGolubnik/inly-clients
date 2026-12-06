/*
 * ChatRequestResults.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: собирает ответы системы, которые ждёт ViewModel чата: выбран файл, дан или не дан микрофон и камера,
 * просьба выполнена.
 * Зачем: окна системы (выбор файла, разрешения, камера) открывает экран, а ViewModel получает только итог.
 * Связи: строится из ChatViewModel; пользуется ChatRequestEffect.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.runtime.Immutable
import chat.inly.messenger.features.communication.chat.ChatViewModel
import java.io.File

/**
 * Ответы системы.
 *
 * @property onMedia выбрано или снято фото или видео: адрес `content://` и признак видео.
 * @property onDocument выбран документ: адрес `content://`.
 * @property onMicrophone микрофон выдан или нет.
 * @property onVideoNotePermission камера и микрофон для кружка выданы оба или нет (C-0054).
 * @property onCameraDenied камера не выдана.
 * @property onHandled просьба экрану выполнена.
 * @property fileOf файл вложения по имени в папке вложений.
 */
@Immutable
internal class ChatRequestResults(
    val onMedia: (String, Boolean) -> Unit = { _, _ -> },
    val onDocument: (String) -> Unit = {},
    val onMicrophone: (Boolean) -> Unit = {},
    val onVideoNotePermission: (Boolean) -> Unit = {},
    val onCameraDenied: () -> Unit = {},
    val onHandled: () -> Unit = {},
    val fileOf: (String) -> File? = { null },
) {
    /** Наборы ответов. */
    companion object {
        /** Ответы, привязанные к ViewModel [model]. */
        fun of(model: ChatViewModel) = ChatRequestResults(
            onMedia = model.attachments::onMediaPicked,
            onDocument = model.attachments::onDocumentPicked,
            onMicrophone = model.voice::onPermissionResult,
            onVideoNotePermission = model.videoNote::onPermissionResult,
            onCameraDenied = model.attachments::onCameraDenied,
            onHandled = model.search::onRequestHandled,
            fileOf = model::fileOf,
        )
    }
}
