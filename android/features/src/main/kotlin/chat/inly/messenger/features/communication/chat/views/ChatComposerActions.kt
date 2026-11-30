/*
 * ChatComposerActions.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: действия нижней части чата одним набором: поле ввода, вложения, голосовое, уведомление над полем.
 * Зачем: поле ввода получает один параметр вместо пятнадцати, а превью — набор-пустышку.
 * Связи: строится из ChatViewModel; пользуются ChatComposerView и ChatContent.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.runtime.Immutable
import chat.inly.messenger.features.communication.chat.ChatViewModel

/**
 * Действия поля ввода.
 *
 * @property onTextChange текст изменился.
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
 */
@Immutable
internal class ChatComposerActions(
    val onTextChange: (String) -> Unit = {},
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
) {
    /** Наборы действий. */
    companion object {
        /** Действия, привязанные к ViewModel [model]; переход в настройки приходит снаружи. */
        fun of(model: ChatViewModel, onOpenSettings: () -> Unit) = ChatComposerActions(
            onTextChange = model.composer::onTextChange,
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
        )
    }
}
