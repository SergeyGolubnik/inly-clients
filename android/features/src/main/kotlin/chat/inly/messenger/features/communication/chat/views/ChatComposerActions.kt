/*
 * ChatComposerActions.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: действия нижней части чата одним набором: поле ввода, подсказки «@», вложения, голосовое, уведомление
 * над полем, крестик плашки превью ссылки; сюда же — файл вложения для её миниатюры.
 * Зачем: поле ввода получает один параметр вместо пятнадцати, а превью — набор-пустышку.
 * Связи: строится из ChatViewModel; пользуются ChatComposerView и ChatContent.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.runtime.Immutable
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.features.communication.chat.ChatViewModel
import java.io.File

/**
 * Действия поля ввода.
 *
 * @property onTextChange текст изменился.
 * @property onMentionPicked выбран участник из подсказок «@» (C-0052).
 * @property onDismissLinkPreview крестик плашки превью ссылки (C-0053).
 * @property onSend отправить.
 * @property onCancelAccessory убрать полоску «Ответ …» или «Изменение сообщения».
 * @property onGallery «Фото и видео».
 * @property onCamera «Камера».
 * @property onVideo «Снять видео».
 * @property onDocument «Документ».
 * @property onVoiceStart начало записи; аргумент — выдан ли микрофон.
 * @property onVoiceCancel запись отменена.
 * @property onVoiceLock запись закреплена.
 * @property onVoiceFinish запись закончена и отправляется.
 * @property onDismissNotice убрать уведомление над полем.
 * @property onOpenSettings открыть настройки приложения.
 * @property fileOf файл вложения по имени в папке вложений: миниатюра картинки превью (C-0053).
 */
@Immutable
internal class ChatComposerActions(
    val onTextChange: (String) -> Unit = {},
    val onMentionPicked: (ChatUiState.MentionSuggestion) -> Unit = {},
    val onDismissLinkPreview: () -> Unit = {},
    val onSend: () -> Unit = {},
    val onCancelAccessory: () -> Unit = {},
    val onGallery: () -> Unit = {},
    val onCamera: () -> Unit = {},
    val onVideo: () -> Unit = {},
    val onDocument: () -> Unit = {},
    val onVoiceStart: (Boolean) -> Unit = {},
    val onVoiceCancel: () -> Unit = {},
    val onVoiceLock: () -> Unit = {},
    val onVoiceFinish: () -> Unit = {},
    val onDismissNotice: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val fileOf: (String) -> File? = { null },
) {
    /** Наборы действий. */
    companion object {
        /** Действия, привязанные к ViewModel [model]; переход в настройки приходит снаружи. */
        fun of(model: ChatViewModel, onOpenSettings: () -> Unit) = ChatComposerActions(
            onTextChange = model.composer::onTextChange,
            onMentionPicked = model.composer::onMentionPicked,
            onDismissLinkPreview = model.composer::onDismissLinkPreview,
            onSend = model.composer::onSend,
            onCancelAccessory = model.composer::onCancelAccessory,
            onGallery = model.attachments::onChooseGallery,
            onCamera = model.attachments::onChooseCamera,
            onVideo = model.attachments::onChooseVideoCamera,
            onDocument = model.attachments::onChooseDocument,
            onVoiceStart = model.voice::onStart,
            onVoiceCancel = model.voice::onCancel,
            onVoiceLock = model.voice::onLock,
            onVoiceFinish = model.voice::onFinish,
            onDismissNotice = model.search::onDismissNotice,
            onOpenSettings = onOpenSettings,
            fileOf = model::fileOf,
        )
    }
}
