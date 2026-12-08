/*
 * ChatComposerActions.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: действия нижней части чата одним набором: поле ввода, подсказки «@», вложения, голосовое и видеокружок
 * (C-0054), уведомление над полем, крестик плашки превью ссылки; сюда же — файл вложения для её миниатюры.
 * Отложенные сообщения (C-0069): «Отправить позже», выбор времени, плашка и список запланированных.
 * Зачем: поле ввода получает один параметр вместо пятнадцати, а превью — набор-пустышку.
 * Связи: строится из ChatViewModel; пользуются ChatComposerView и ChatContent.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.runtime.Immutable
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.features.communication.chat.ChatViewModel
import chat.inly.messenger.services.messages.videonote.VideoNoteHost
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
 * @property onVoiceStart начало записи; аргументы — выдан ли микрофон и выдана ли камера.
 * @property onVoiceCancel запись отменена.
 * @property onVoiceLock запись закреплена.
 * @property onVoiceFinish запись закончена и отправляется.
 * @property onVideoNoteHost круг предпросмотра кружка отдал окно камеры (C-0054).
 * @property onVideoNoteFlip сменить камеру во время записи кружка (C-0054).
 * @property onDismissNotice убрать уведомление над полем.
 * @property onOpenSettings открыть настройки приложения.
 * @property fileOf файл вложения по имени в папке вложений: миниатюра картинки превью (C-0053).
 * @property onSendLater долгое нажатие на «Отправить»: лист выбора времени (C-0069).
 * @property onSchedulePick время отправки выбрано, секунды Unix.
 * @property onScheduleDismiss лист выбора времени закрыт без изменений.
 * @property onScheduledOpen плашка «Запланировано»: открыть список отложенных.
 * @property onScheduledDismiss список отложенных закрыт.
 * @property onScheduledSendNow «Отправить сейчас»: id отложенного сообщения.
 * @property onScheduledChangeTime «Изменить время»: id отложенного сообщения.
 * @property onScheduledDelete «Удалить»: id отложенного сообщения.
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
    val onVoiceStart: (Boolean, Boolean) -> Unit = { _, _ -> },
    val onVoiceCancel: () -> Unit = {},
    val onVoiceLock: () -> Unit = {},
    val onVoiceFinish: () -> Unit = {},
    val onVideoNoteHost: (VideoNoteHost) -> Unit = {},
    val onVideoNoteFlip: () -> Unit = {},
    val onDismissNotice: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val fileOf: (String) -> File? = { null },
    val onSendLater: () -> Unit = {},
    val onSchedulePick: (Long) -> Unit = {},
    val onScheduleDismiss: () -> Unit = {},
    val onScheduledOpen: () -> Unit = {},
    val onScheduledDismiss: () -> Unit = {},
    val onScheduledSendNow: (String) -> Unit = {},
    val onScheduledChangeTime: (String) -> Unit = {},
    val onScheduledDelete: (String) -> Unit = {},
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
            // Жест кнопки записи уходит голосовому или кружку — по запомненному режиму (C-0054).
            onVoiceStart = { mic, camera ->
                if (model.isVideoNoteMode()) model.videoNote.onStart(camera, mic) else model.voice.onStart(mic)
            },
            onVoiceCancel = { if (model.isVideoNoteMode()) model.videoNote.onCancel() else model.voice.onCancel() },
            onVoiceLock = { if (model.isVideoNoteMode()) model.videoNote.onLock() else model.voice.onLock() },
            onVoiceFinish = { if (model.isVideoNoteMode()) model.videoNote.onFinish() else model.voice.onFinish() },
            onVideoNoteHost = model.videoNote::onHost,
            onVideoNoteFlip = model.videoNote::onFlip,
            onDismissNotice = model.search::onDismissNotice,
            onOpenSettings = onOpenSettings,
            fileOf = model::fileOf,
            onSendLater = model.composer::onSendLater,
            onSchedulePick = model.composer::onSchedulePick,
            onScheduleDismiss = model::onScheduleDismiss,
            onScheduledOpen = model::onScheduledOpen,
            onScheduledDismiss = model::onScheduledDismiss,
            onScheduledSendNow = model::onScheduledSendNow,
            onScheduledChangeTime = model::onScheduledChangeTime,
            onScheduledDelete = model::onScheduledDelete,
        )
    }
}
