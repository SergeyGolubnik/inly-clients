/*
 * ChatVideoNote.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: запись видеокружка (C-0054, ADR-074) кнопкой записи: палец лёг — круг предпросмотра и запись с
 * фронтальной камеры (если есть оба разрешения и звук свободен), влево — отмена, вверх — «замок», отпустили —
 * отправка; короткое касание (короче секунды) не отправляет запись, а переключает кнопку «голос ↔ кружок»;
 * на пределе [MessagesTuning.VIDEO_NOTE_MAX_SECONDS] запись уходит сама.
 * Зачем: кружки «как в Telegram» (ADR-074) по образцу голосовых (ChatVoice); запись ведёт VideoNoteRecorder, экран
 * только рисует круг и ловит жест.
 * Связи: ChatContext, VideoNoteRecorder, AndroidVideoNoteHost, AttachmentPreparer, MessagesService; пользуется
 * ChatViewModel; аналог на iOS — ContactChatViewModel+VideoNote.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatRequest
import chat.inly.messenger.features.communication.chat.presentation.noticeText
import chat.inly.messenger.services.messages.PrepareOutcome
import chat.inly.messenger.services.messages.videonote.VideoNoteHost
import chat.inly.messenger.services.messages.videonote.VideoNoteRecord
import kotlinx.coroutines.launch

/**
 * Запись видеокружка.
 *
 * @property ctx основа контроллеров.
 */
public class ChatVideoNote internal constructor(private val ctx: ChatContext) {
    /** Запись уже началась: камера открылась и пишет. */
    private var started = false

    /** Палец отпущен раньше, чем камера открылась: жест закончился до записи. */
    private var released = false

    /** Запись останавливается и уходит: повторный жест её не трогает. */
    private var finishing = false

    /** Палец лёг на кнопку; [cameraGranted] и [micGranted] — выданы ли разрешения на камеру и микрофон. */
    public fun onStart(cameraGranted: Boolean, micGranted: Boolean) {
        when {
            ctx.env.audioBusy() -> ctx.notice(UiText.Res(R.string.chat_voice_busy))
            !cameraGranted || !micGranted -> ctx.request(ChatRequest.VideoNotePermission)
            else -> {
                ctx.deps.player.stop()
                started = false
                released = false
                ctx.update { it.copy(videoNoteActive = true, videoNoteLocked = false) }
            }
        }
    }

    /**
     * Круг предпросмотра отдал окно камеры: запись начинается. Камеры или микрофона нет — круг убирается, а человек
     * получает уведомление с кнопкой настроек.
     */
    public fun onHost(host: VideoNoteHost) {
        // Запись кружков есть не в каждой сборке (десктоп, просмотр).
        val recorder = ctx.deps.videoNotes ?: return
        ctx.scope.launch {
            if (!recorder.start(host)) {
                close()
                cameraDenied()
                return@launch
            }
            // Сеанс отменили, пока камера открывалась (влево, уход с экрана): запись не нужна.
            if (!ctx.local.videoNoteActive) {
                recorder.cancel()
                return@launch
            }
            started = true
            // Палец отпущен до открытия камеры: жест уже кончился — это короткое касание.
            if (released) {
                released = false
                cancelRecording()
                switchMode()
            }
        }
    }

    /** Ответ на запрос разрешений: выданы — подсказка нажать снова; отказ — уведомление с кнопкой настроек. */
    public fun onPermissionResult(granted: Boolean) {
        if (granted) ctx.notice(UiText.Res(R.string.chat_videoNote_record)) else cameraDenied()
    }

    /** Отмена: влево или корзина. */
    public fun onCancel() {
        ctx.deps.videoNotes?.cancel()
        started = false
        released = false
        finishing = false
        ctx.update { it.copy(videoNoteActive = false, videoNoteLocked = false) }
    }

    /** «Замок»: запись продолжается без пальца. */
    public fun onLock() {
        ctx.update { it.copy(videoNoteLocked = true) }
    }

    /** Смена камеры посреди записи. */
    public fun onFlip() {
        ctx.deps.videoNotes?.switchCamera()
    }

    /** Палец отпущен (без замка), «Отправить» (с замком) или предел записи: запись останавливается и уходит. */
    public fun onFinish() {
        if (finishing || !ctx.local.videoNoteActive) return
        // Камера ещё не открылась: палец отпущен раньше — жест кончится коротким касанием после старта.
        if (!started) {
            released = true
            return
        }
        finishing = true
        ctx.scope.launch {
            // Запись; короче порога — случайное касание, а не кружок.
            val record = ctx.deps.videoNotes?.stop()
            close()
            finishing = false
            if (record == null) {
                switchMode()
                return@launch
            }
            send(record)
        }
    }

    /** Запись [record] готовится и уходит в чат без подписи, как голосовое. */
    private suspend fun send(record: VideoNoteRecord) {
        when (val outcome = ctx.deps.preparer.videoNote(record.file, record.durationMs)) {
            is PrepareOutcome.Failed -> ctx.notice(outcome.reason.noticeText(ctx.env.maxFileBytes()))
            is PrepareOutcome.Ready -> ctx.deps.messages.sendAttachment(
                attachment = outcome.attachment,
                caption = "",
                contactId = ctx.contactId,
                replyTo = ctx.local.replyingToId,
            )
        }
        ctx.update { it.copy(replyingToId = null) }
    }

    /** Запись отменяется: камера выключается, файл удаляется. */
    private fun cancelRecording() {
        ctx.deps.videoNotes?.cancel()
        started = false
        close()
    }

    /** Сеанс кружка кончился: круга нет, «замок» снят. */
    private fun close() {
        started = false
        released = false
        ctx.update { it.copy(videoNoteActive = false, videoNoteLocked = false) }
    }

    /** Короткое касание: кнопка меняет режим — голосовое или кружок (последний выбор запоминается). */
    private fun switchMode() {
        // Новый режим: кружок, если был голос, и наоборот.
        val video = !ctx.deps.chatPrefs.prefs.value.videoNoteMode
        ctx.deps.chatPrefs.setVideoNoteMode(video)
        ctx.notice(UiText.Res(if (video) R.string.chat_videoNote_record else R.string.chat_voice_record))
    }

    /** Камера или микрофон запрещены: уведомление с кнопкой настроек. */
    private fun cameraDenied() {
        ctx.notice(UiText.Res(R.string.chat_videoNote_cameraDenied), opensSettings = true)
    }
}
