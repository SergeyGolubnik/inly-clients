/*
 * AttachmentTransfersImpl.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: скачивает чужое вложение, кладёт файл в папку вложений и подтверждает серверу «сохранил» (там файл
 * стирается); сначала ссылка на файл попадает в историю на диске, потом подтверждение. Автозагрузка новых входящих по
 * правилам «Данных и хранилища».
 * Зачем: файл — только на телефонах собеседников (ADR-0037 iOS); подтверждение до записи ссылки оставило бы «Файл
 * недоступен» (владелец 19.10, ERR-0265 iOS).
 * Связи: реализует AttachmentTransfers; пользуется MessagesCore, AttachmentsBackend и AttachmentMime; тест —
 * AttachmentTransfersTest; аналог на iOS — MessagesService+Attachments.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.AttachmentTransfer
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.launch

/**
 * Передача вложений.
 *
 * @property core общая основа сообщений.
 * @property files файлы вложений.
 */
internal class AttachmentTransfersImpl(
    private val core: MessagesCore,
    override val files: AttachmentFiles,
) : AttachmentTransfers {
    /** Скачивает вложение и подтверждает «сохранил». */
    override suspend fun download(messageId: String, contactId: String) {
        // Вложение, которое можно скачать: не на телефоне, лежит на сервере, передача не идёт.
        val attachment = core.parts.store.message(contactId, messageId)?.attachment
        val serverId = attachment?.serverId
        if (attachment == null || serverId == null || !attachment.downloadable()) return
        core.parts.store.update(contactId, messageId) {
            it.copy(attachment = it.attachment?.copy(transfer = AttachmentTransfer.DOWNLOADING, progress = 0f))
        }
        when (val reply = core.parts.attachments.download(serverId)) {
            is BackendResult.Success -> saved(messageId, contactId, attachment, serverId, reply.value)
            is BackendResult.Failure -> {
                // Причина; файл, которого уже нет на сервере, больше не предлагается.
                val failure = MessageFailure.from(reply.error)
                val gone = failure == MessageFailure.ATTACHMENT_GONE || failure == MessageFailure.NOT_FOUND
                core.parts.store.update(contactId, messageId) { message ->
                    // Вложение после неудачи: передача остановлена, пропавший файл больше не предлагается.
                    val current = message.attachment
                    message.copy(
                        attachment = current?.copy(
                            transfer = AttachmentTransfer.IDLE,
                            available = current.available && !gone,
                        ),
                    )
                }
                AppLog.note("вложения: не скачано (${failure.code})")
            }
        }
    }

    /** Автозагрузка новых входящих по правилам: фото и голосовые — всегда, видео и документы — по Wi‑Fi. */
    fun autoDownload(fresh: List<ChatMessage>) {
        // Правила и сеть на этот момент.
        val policy = core.parts.prefs.prefs.value.autoDownload
        val unmetered = core.parts.env.isUnmetered()
        for (message in fresh) {
            // Вложение новой записи.
            val attachment = message.attachment ?: continue
            // Копия для нового участника не нужна тому, у кого есть само сообщение.
            val original = message.alb?.copy?.let { core.parts.store.message(message.contactId, it) }?.attachment
            val spare = original?.let { it.isLocal || it.available } == true
            // Свой стикер (C-0126) мал и без картинки бесполезен: качается всегда.
            val wanted = attachment.stickerEmoji != null || policy.allows(attachment.kind, unmetered)
            if (!spare && attachment.available && wanted) {
                core.scope.launch { download(message.id, message.contactId) }
            }
        }
    }

    /** Файл скачан: сохраняется, ссылка уходит в историю на диске, затем подтверждение серверу. */
    private suspend fun saved(
        messageId: String,
        contactId: String,
        attachment: ChatAttachment,
        serverId: String,
        bytes: ByteArray,
    ) {
        // Имя файла: документ — под исходным именем в своей подпапке.
        val name = files.write(
            bytes,
            AttachmentMime.extension(attachment.mime, attachment.name),
            if (attachment.kind == AttachmentKind.FILE) attachment.name else null,
        )
        core.parts.store.update(contactId, messageId) {
            it.copy(
                attachment = it.attachment?.copy(localFile = name, transfer = AttachmentTransfer.IDLE, progress = 1f),
            )
        }
        AppLog.note("вложения: скачано (${attachment.kind.wire}, ${bytes.size / BYTES_PER_KB} КБ)")
        // Сначала ссылка на файл — в историю на диске, потом «сохранил»: по подтверждению сервер стирает файл.
        core.parts.store.flush()
        core.parts.attachments.confirm(serverId)
        core.parts.store.update(contactId, messageId) { it.copy(attachment = it.attachment?.copy(available = false)) }
    }

    /** Файл можно скачать: его нет на телефоне, он лежит на сервере и передача не идёт. */
    private fun ChatAttachment.downloadable(): Boolean = !isLocal && available && transfer == AttachmentTransfer.IDLE

    /** Значения передачи. */
    private companion object {
        /** Байт в килобайте: размер в журнале. */
        const val BYTES_PER_KB = 1024
    }
}
