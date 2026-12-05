// Вложения и голосовые на десктопе (C-0027 Ф2): файл с диска копируется как есть (без сжатия фото/видео,
// это Ф3); запись и проигрывание голосовых — Ф3, пока «не умеет».
package chat.inly.messenger.services.desktop

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.services.messages.AttachmentFiles
import chat.inly.messenger.services.messages.AttachmentPreparer
import chat.inly.messenger.services.messages.PrepareFailure
import chat.inly.messenger.services.messages.PrepareOutcome
import chat.inly.messenger.services.messages.voice.VoicePlayback
import chat.inly.messenger.services.messages.voice.VoicePlayer
import chat.inly.messenger.services.messages.voice.VoiceRecord
import chat.inly.messenger.services.messages.voice.VoiceRecorder
import chat.inly.messenger.services.messages.voice.VoiceRecordingState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** Источник — путь к файлу на диске (из диалога выбора или перетаскивания). */
internal class FileAttachmentPreparer(
    private val files: AttachmentFiles,
    private val maxBytes: () -> Long,
    private val io: CoroutineDispatcher,
) : AttachmentPreparer {
    override suspend fun photo(source: String, hd: Boolean): PrepareOutcome = copy(source, AttachmentKind.IMAGE)

    override suspend fun video(source: String, hd: Boolean): PrepareOutcome = copy(source, AttachmentKind.VIDEO)

    override suspend fun document(source: String): PrepareOutcome = copy(source, AttachmentKind.FILE)

    override suspend fun voice(recording: File, durationMs: Int): PrepareOutcome = PrepareOutcome.Failed(PrepareFailure.UNSUPPORTED)

    /** Картинка превью ссылки (C-0053): ImageIO, ≤ 600 px, JPEG с понижением качества до предела. */
    override suspend fun linkImage(image: ByteArray): PrepareOutcome = withContext(io) {
        val jpeg = runCatching { DesktopLinkImage.shrink(image) }.getOrNull()
            ?: return@withContext PrepareOutcome.Failed(PrepareFailure.UNREADABLE)
        val local = files.write(jpeg.bytes, "jpg")
        PrepareOutcome.Ready(
            ChatAttachment(kind = AttachmentKind.IMAGE, mime = "image/jpeg", size = jpeg.bytes.size.toLong(),
                width = jpeg.width, height = jpeg.height, localFile = local),
        )
    }

    private suspend fun copy(source: String, kind: AttachmentKind): PrepareOutcome = withContext(io) {
        val file = File(source)
        val size = if (file.isFile) file.length() else 0L
        when {
            size <= 0 -> PrepareOutcome.Failed(PrepareFailure.UNREADABLE)
            size > maxBytes() -> PrepareOutcome.Failed(PrepareFailure.TOO_LARGE)
            else -> try {
                val mime = Files.probeContentType(file.toPath()) ?: "application/octet-stream"
                val local = file.inputStream().use { files.save(it, file.extension, file.name) }
                // Размер — по скопированному: файл мог измениться между проверкой и чтением (сервер ждал бы байты).
                val copied = files.file(local).length()
                if (copied <= 0) PrepareOutcome.Failed(PrepareFailure.UNREADABLE)
                else PrepareOutcome.Ready(ChatAttachment(kind = kind, mime = mime, size = copied, name = file.name, localFile = local))
            } catch (error: IOException) {
                AppLog.note("вложения: файл не скопирован (${error.javaClass.simpleName})")
                PrepareOutcome.Failed(PrepareFailure.UNREADABLE)
            }
        }
    }
}

/** Запись голосовых на десктопе — Ф3. */
internal object NoVoiceRecorder : VoiceRecorder {
    override val state: StateFlow<VoiceRecordingState> = MutableStateFlow(VoiceRecordingState())
    override fun start(): Boolean = false
    override fun stop(): VoiceRecord? = null
    override fun cancel() = Unit
}

/** Проигрывание голосовых на десктопе — Ф3. */
internal object NoVoicePlayer : VoicePlayer {
    override val state: StateFlow<VoicePlayback> = MutableStateFlow(VoicePlayback())
    override fun toggle(messageId: String, file: File) = Unit
    override fun seek(positionMs: Int) = Unit
    override fun cycleSpeed() = Unit
    override fun stop() = Unit
}
