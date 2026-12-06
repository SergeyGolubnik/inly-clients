/*
 * ChatVoice.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: запись голосового сообщения: палец лёг на микрофон — запись пошла (если есть разрешение и звук
 * свободен), влево — отмена, вверх — «замок», отпустили — отправка; слишком короткая запись не уходит, а подсказывает
 * «Удерживайте, чтобы записать» — или, если кружки в сборке есть, переключает кнопку на видеокружок (C-0054).
 * Зачем: голосовые «как в WhatsApp» (ADR-0037 iOS); запись начинается с касания (ERR-0237 iOS), а не после жеста; звук
 * разговора и звонка не трогается — во время них записи нет (`chat_voice_busy`).
 * Связи: ChatContext, VoiceRecorder, AttachmentPreparer, MessagesService; пользуется ChatViewModel; аналог на iOS —
 * ContactChatViewModel+Voice.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentState
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.features.communication.chat.model.ChatRequest
import chat.inly.messenger.features.communication.chat.presentation.noticeText
import chat.inly.messenger.services.messages.PrepareOutcome
import kotlinx.coroutines.launch

/**
 * Запись голосового.
 *
 * @property ctx основа контроллеров.
 */
public class ChatVoice internal constructor(private val ctx: ChatContext) {
    /** Палец лёг на микрофон; [micGranted] — разрешение на микрофон выдано. */
    public fun onStart(micGranted: Boolean) {
        when {
            ctx.env.audioBusy() -> ctx.notice(UiText.Res(R.string.chat_voice_busy))
            !micGranted -> ctx.request(ChatRequest.RecordPermission)
            else -> {
                ctx.deps.player.stop()
                if (!ctx.deps.recorder.start()) micDenied()
            }
        }
    }

    /** Ответ на запрос разрешения: выдано — подсказка нажать снова; отказ — уведомление с кнопкой настроек. */
    public fun onPermissionResult(granted: Boolean) {
        if (granted) ctx.notice(UiText.Res(R.string.chat_voice_record)) else micDenied()
    }

    /** Отмена: влево или корзина. */
    public fun onCancel() {
        ctx.deps.recorder.cancel()
        ctx.update { it.copy(voiceLocked = false) }
    }

    /** «Замок»: запись продолжается без пальца. */
    public fun onLock() {
        ctx.update { it.copy(voiceLocked = true) }
    }

    /** Палец отпущен (без замка) или «Отправить» (с замком): запись останавливается и уходит. */
    public fun onFinish() {
        // Запись; короче порога — случайное касание.
        val record = ctx.deps.recorder.stop()
        ctx.update { it.copy(voiceLocked = false) }
        if (record == null) {
            // Короткое касание переключает кнопку на кружок, если кружки в этой сборке есть (C-0054).
            if (ctx.deps.videoNotes == null) ctx.notice(UiText.Res(R.string.chat_voice_record)) else switchMode()
            return
        }
        ctx.scope.launch {
            when (val outcome = ctx.deps.preparer.voice(record.file, record.durationMs)) {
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
    }

    /** «Играть» или «Пауза» голосового; не скачано — скачивается; звук занят — уведомление. */
    public fun onPlay(row: ChatMessageRow) {
        // Вложение голосового.
        val attachment = row.attachment ?: return
        if (attachment.state == InlyAttachmentState.Download) {
            ctx.scope.launch { ctx.deps.messages.download(row.id, ctx.contactId) }
            return
        }
        if (ctx.env.audioBusy()) {
            ctx.notice(UiText.Res(R.string.chat_voice_busy))
            return
        }
        // Запись как есть; файла на телефоне нет — играть нечего.
        val file = attachment.localFile ?: return
        ctx.deps.player.toggle(row.id, ctx.deps.messages.files.file(file))
    }

    /** Следующая скорость голосового. */
    public fun onSpeed() {
        ctx.deps.player.cycleSpeed()
    }

    /** Микрофон запрещён: уведомление с кнопкой настроек. */
    private fun micDenied() {
        ctx.notice(UiText.Res(R.string.chat_voice_micDenied), opensSettings = true)
    }

    /** Короткое касание: кнопка меняет режим — голосовое или кружок (последний выбор запоминается, C-0054). */
    private fun switchMode() {
        // Новый режим: кружок, если был голос, и наоборот.
        val video = !ctx.deps.chatPrefs.prefs.value.videoNoteMode
        ctx.deps.chatPrefs.setVideoNoteMode(video)
        ctx.notice(UiText.Res(if (video) R.string.chat_videoNote_record else R.string.chat_voice_record))
    }
}
