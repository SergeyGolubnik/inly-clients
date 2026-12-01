/*
 * SealedMessagesBackend.kt
 * Inly Android · Services · Сквозное шифрование
 *
 * Что делает: обёртка сервера сообщений: исходящий текст (и правку) шифрует конвертами, входящие конверты ленты
 * расшифровывает в обычный текст; остальное — как есть (protocol/e2e.md).
 * Зачем: экраны, история и отправка не знают о шифровании — меняется только то, что уходит на сервер и приходит с
 * него. Пока у собеседника нет ключей (старая сборка) или сервер выключил E2E — текст уходит открыто.
 * Связи: оборачивает HttpMessagesBackend; шифрует E2eEngine; содержимое — E2eContent.
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.messages.MessageFeedItem
import chat.inly.messenger.services.messages.MessageFeedPage
import chat.inly.messenger.services.messages.MessagesBackend
import chat.inly.messenger.services.messages.OutgoingMessage
import chat.inly.messenger.services.messages.SentMessage
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

/**
 * Сервер сообщений со сквозным шифрованием.
 *
 * @property inner сервер без шифрования.
 * @property engine ключи и сеансы.
 */
internal class SealedMessagesBackend(
    private val inner: MessagesBackend,
    private val engine: E2eEngine,
    private val keys: AttachmentKeys? = null,
) : MessagesBackend by inner {

    override suspend fun feed(since: Long, limit: Int): BackendResult<MessageFeedPage> {
        // Ключи публикуются до ленты: устройство, которое ещё не писало, тоже получает шифрованное (ERR-0066).
        engine.ready()
        val page = inner.feed(since, limit)
        if (page !is BackendResult.Success) return page
        val items = page.value.items.map { opened(it) }
        return BackendResult.Success(page.value.copy(items = items))
    }

    override suspend fun send(message: OutgoingMessage): BackendResult<SentMessage> {
        val text = message.text.takeIf { it.isNotEmpty() }
        // Ключ шифрованного вложения (SealedAttachmentsBackend) — внутри конверта.
        val attachment = message.attachmentId?.let { keys?.get(it) }
        if (text == null && attachment == null) return inner.send(message)
        return withEnvelopes(message.contactId, E2eContent(text = text, attachment = attachment)) { envelopes ->
            if (envelopes == null) inner.send(message) else inner.send(message.copy(envelopes = envelopes))
        }
    }

    override suspend fun edit(id: String, text: String, contactId: String): BackendResult<Unit> =
        withEnvelopes(contactId, E2eContent(text = text)) { envelopes ->
            if (envelopes == null) inner.edit(id, text, contactId) else inner.editSealed(id, envelopes)
        }

    /** Шифрует [content] и отправляет [send]; devices_mismatch / e2e_required — связки заново и один повтор. */
    private suspend fun <T> withEnvelopes(
        contactId: String,
        content: E2eContent,
        send: suspend (List<chat.inly.messenger.services.backend.dto.EnvelopeOutDto>?) -> BackendResult<T>,
    ): BackendResult<T> {
        val bytes = JSON.encodeToString(E2eContent.serializer(), content).toByteArray()
        repeat(2) { attempt ->
            val sealed = engine.seal(contactId, bytes)
            val result = send((sealed as? SealOutcome.Sealed)?.envelopes)
            val code = (result as? BackendResult.Failure)?.error.let { it as? BackendError.Http }?.code
            val mismatch = code == BackendErrorCode.DEVICES_MISMATCH || code == BackendErrorCode.E2E_REQUIRED
            if (!mismatch || attempt == 1) return result
            engine.forgetDevices(contactId)
            engine.forgetDevices(E2eEngine.SELF)
        }
        error("unreachable")
    }

    /** Запись ленты с конвертом → с расшифрованным текстом; не вышло — текст-заглушка. */
    private suspend fun opened(item: MessageFeedItem): MessageFeedItem {
        val envelope = item.envelope ?: return item
        if (item.deleted) return item.copy(envelope = null)
        val plain = engine.open(item.contactId, item.outgoing, envelope)
        val content = plain?.let {
            runCatching { JSON.decodeFromString(E2eContent.serializer(), it.decodeToString()) }.getOrNull()
        }
        if (content == null) {
            if (plain != null) AppLog.note("e2e: содержимое не разобрано (${plain.size} байт)")
            return item.copy(text = unreadable(), envelope = null)
        }
        // Ключ вложения — для скачивания; настоящие тип, имя и размер — вместо тех, что видел сервер.
        val key = content.attachment?.takeIf { it.id == item.attachment?.serverId }
        key?.let { keys?.put(it) }
        val attachment = key?.let { k -> item.attachment?.copy(mime = k.mime, name = k.name, size = k.size) }
            ?: item.attachment
        return item.copy(text = content.text, attachment = attachment, envelope = null)
    }

    /** Значения обёртки. */
    internal companion object {
        /**
         * Текст сообщения, которое не удалось расшифровать, на языке [language] (ru/de, иначе en); тексты — как
         * `chat.message.unreadable` на iOS. Ресурсов здесь нет (модуль общий с десктопом) — выбор по языку.
         */
        fun unreadable(language: String = Locale.getDefault().language): String = when (language) {
            "ru" -> "🔒 Не удалось расшифровать сообщение"
            "de" -> "🔒 Nachricht konnte nicht entschlüsselt werden"
            else -> "🔒 Couldn't decrypt this message"
        }

        private val JSON = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true // `v` обязан быть в JSON (e2e.md) — iOS без него не разбирал содержимое
        }
    }
}

/**
 * Содержимое конверта (protocol/e2e.md § Содержимое): версия, текст и ключ шифрованного вложения.
 *
 * @property v версия формата.
 * @property text текст или подпись.
 * @property attachment ключ, тип, имя и размер шифрованного вложения.
 */
@Serializable
internal data class E2eContent(val v: Int = 1, val text: String? = null, val attachment: AttachmentKey? = null)
