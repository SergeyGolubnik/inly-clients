/*
 * MessageSenderImpl.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: отправляет свои сообщения: сразу кладёт в ленту «отправляется», грузит файл вложения частями, шлёт
 * сообщение на сервер и ставит id сервера или «не отправлено» с кодом причины; повтор идёт тем же `client_id`.
 * Зачем: сервер не дублирует повтор с тем же ключом, поэтому «Повторить» безопасно; пока файл грузится, пузырь
 * показывает прогресс (ADR-0037 iOS).
 * Связи: реализует MessageSender; пользуется MessagesCore, AttachmentUploader и MessagesBackend; тест —
 * MessageSenderTest; аналог на iOS — MessagesService+Actions (send, retry, deliver).
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.AttachmentTransfer
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.backend.BackendResult
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Отправка сообщений.
 *
 * @property core общая основа сообщений.
 * @property uploader загрузка файлов вложений.
 */
internal class MessageSenderImpl(
    private val core: MessagesCore,
    private val uploader: AttachmentUploader,
) : MessageSender {
    /** Текст: пустой не отправляется; черновик очищается, «печатает…» гаснет. */
    override suspend fun send(
        text: String,
        contactId: String,
        replyTo: String?,
        forwarded: Boolean,
        mentions: List<ChatMention>,
        linkPreview: LinkPreview?,
    ): MessageFailure? {
        // Текст без пробелов по краям; упоминания сдвигаются на обрезанное начало.
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        val dropped = text.indexOf(trimmed)
        val marks = if (GroupChat.isGroup(contactId)) {
            ChatMention.valid(trimmed, ChatMention.shifted(mentions, dropped))
        } else {
            emptyList()
        }
        // Сообщение «отправляется» попадает в ленту сразу.
        val preview = linkPreview?.takeIf { it.fits(trimmed) }?.copy(image = false)
        val message = outgoing(contactId, trimmed, null, replyTo, forwarded)
            .copy(mentions = marks, linkPreview = preview)
        core.parts.store.insert(message)
        core.parts.prefs.setDraft(contactId, "")
        core.signalTyping(contactId, on = false)
        return deliver(message.id, contactId)
    }

    /** Вложение с подписью; подпись может быть пустой. */
    override suspend fun sendAttachment(
        attachment: ChatAttachment,
        caption: String,
        contactId: String,
        replyTo: String?,
        forwarded: Boolean,
        linkPreview: LinkPreview?,
    ): MessageFailure? {
        // Подпись без пробелов по краям; пустая — без текста.
        val text = caption.trim().ifEmpty { null }
        val message = outgoing(contactId, text, attachment, replyTo, forwarded)
            .copy(linkPreview = linkPreview?.takeIf { it.fits(text) })
        core.parts.store.insert(message)
        return deliver(message.id, contactId)
    }

    /** Повтор «не отправлено» тем же `client_id`. */
    override suspend fun retry(messageId: String, contactId: String): MessageFailure? {
        // Сообщение, которое можно повторить.
        val message = core.parts.store.message(contactId, messageId)
        // Ключ идемпотентности повторяемого сообщения.
        val clientId = message?.takeIf { it.outgoing && it.delivery == MessageDelivery.FAILED }?.clientId ?: return null
        core.parts.store.update(contactId, clientId) { it.copy(delivery = MessageDelivery.SENDING, failureCode = null) }
        return deliver(clientId, contactId)
    }

    /** Таймер чата: группа — открытое `disappear_s`, личный — последняя строка `svc: "dt"` (C-0068). */
    override fun disappearTimer(contactId: String): Int =
        core.parts.store.chatTimer(contactId, core.parts.env.groupTimer)

    /** Сервисное «таймер изменён» личного чата: строка сразу в ленте, отправка — как у обычного. */
    override suspend fun setDisappearTimer(contactId: String, seconds: Int): MessageFailure? {
        if (GroupChat.isGroup(contactId) || seconds < 0 || seconds == disappearTimer(contactId)) return null
        val message = outgoing(contactId, null, null, null, false).copy(disappearS = null, disappearSet = seconds)
        core.parts.store.insert(message)
        return deliver(message.id, contactId)
    }

    /** Идёт проход очереди «не отправлено» (второй параллельный не начинается). */
    private val resending = AtomicBoolean(false)

    /**
     * Автоотправка после возвращения сети (C-0033): свои «не отправлено» с отказом `network` по всем чатам
     * по порядку написания, по одному тем же `client_id`; новая ошибка сети — стоп до следующего открытия канала.
     */
    internal suspend fun resendPending() {
        if (!resending.compareAndSet(false, true)) return
        try {
            // Очередь по порядку написания.
            val queue = core.parts.store.chats.value.values.flatten()
                .filter(::waitsForNetwork)
                .sortedWith(compareBy<ChatMessage>({ it.createdAt }, { it.id }))
            for (message in queue) {
                if (retry(message.clientId!!, message.contactId) == MessageFailure.NETWORK) break
            }
        } finally {
            resending.set(false)
        }
    }

    /** Своё «не отправлено» из-за сети: уходит само, когда канал снова открылся. */
    private fun waitsForNetwork(message: ChatMessage): Boolean =
        message.outgoing && message.clientId != null &&
            message.delivery == MessageDelivery.FAILED && message.failureCode == MessageFailure.NETWORK.code

    /** Новое своё сообщение до ответа сервера: его id — ключ идемпотентности. */
    private fun outgoing(
        contactId: String,
        text: String?,
        attachment: ChatAttachment?,
        replyTo: String?,
        forwarded: Boolean,
    ): ChatMessage {
        // Ключ идемпотентности — он же id до ответа сервера.
        val clientId = core.newClientId()
        return ChatMessage(
            id = clientId,
            clientId = clientId,
            contactId = contactId,
            outgoing = true,
            text = text,
            sourceLanguage = core.parts.env.myLanguage(),
            replyTo = replyTo,
            forwarded = forwarded,
            createdAt = core.now(),
            delivery = MessageDelivery.SENDING,
            attachment = attachment,
            // Срок — таймер чата в момент написания (ADR-075); пересланное получает таймер этого чата.
            disappearS = disappearTimer(contactId).takeIf { it > 0 },
        )
    }

    /** Отправляет на сервер своё сообщение из истории; вложение сначала уходит файлом частями. */
    private suspend fun deliver(clientId: String, contactId: String): MessageFailure? {
        // Сообщение из истории и итог загрузки его файла (без вложения — пустой).
        val message = core.parts.store.message(contactId, clientId)
            ?.takeIf { it.text != null || it.attachment != null || it.isService }
            ?: return null
        val upload = if (message.attachment == null) {
            MessageOutcome.Ok<String?>(null)
        } else {
            when (val uploaded = uploader.upload(clientId, contactId)) {
                is MessageOutcome.Ok -> MessageOutcome.Ok(uploaded.value)
                is MessageOutcome.Fail -> uploaded
            }
        }
        return when (upload) {
            is MessageOutcome.Fail -> failed(message, upload.failure)
            is MessageOutcome.Ok -> post(message, upload.value)
        }
    }

    /** Шлёт сообщение [message] с id вложения [attachmentId] и записывает итог. */
    private suspend fun post(message: ChatMessage, attachmentId: String?): MessageFailure? {
        // Сообщение в виде запроса.
        val request = OutgoingMessage(
            clientId = message.clientId.orEmpty(),
            contactId = message.contactId,
            text = message.text.orEmpty(),
            language = message.sourceLanguage,
            replyTo = message.replyTo,
            forwarded = message.forwarded,
            attachmentId = attachmentId,
            mentions = message.displayMentions,
            mentionIds = mentionIds(message),
            linkPreview = message.displayLinkPreview,
            videoNote = message.attachment?.videoNote == true,
            disappearS = message.disappearS,
            disappearSet = message.disappearSet,
        )
        return when (val reply = core.parts.backend.send(request)) {
            is BackendResult.Failure -> failed(message, MessageFailure.from(reply.error))
            is BackendResult.Success -> {
                accepted(message, reply.value)
                null
            }
        }
    }

    /**
     * Открытый список `mentions` (ADR-072): упомянутые и автор сообщения, на которое ответ (если оно не моё) —
     * им пуш придёт и при «без звука». В личном чате — пусто.
     */
    private fun mentionIds(message: ChatMessage): List<String> {
        if (!GroupChat.isGroup(message.contactId)) return emptyList()
        val replied = message.replyTo?.let { core.parts.store.message(message.contactId, it) }
            ?.takeIf { !it.outgoing }?.senderMemberId
        return (message.displayMentions.map { it.memberId } + listOfNotNull(replied))
            .map { it.lowercase() }.distinct().take(ChatMention.MAX)
    }

    /** Сервер принял: сообщение получает id и курсор сервера. */
    private fun accepted(message: ChatMessage, sent: SentMessage) {
        core.parts.store.update(message.contactId, message.clientId.orEmpty()) {
            it.copy(
                id = sent.id,
                seq = sent.seq ?: it.seq,
                targetLanguage = sent.targetLanguage ?: it.targetLanguage,
                delivery = MessageDelivery.SENT,
                failureCode = null,
                // Отсчёт исчезающего — от времени сервера; старый сервер без `created_at` — от времени телефона.
                expiresAt = it.disappearS?.takeIf { dt -> dt > 0 }?.let { dt -> (sent.createdAt ?: it.createdAt) + dt },
            )
        }
        // Вид вложения для журнала.
        val kind = message.attachment?.let { ", ${it.kind.wire}" }.orEmpty()
        AppLog.note("сообщения: отправлено (${message.text?.length ?: 0} знаков$kind)")
    }

    /** Не ушло: «не отправлено» с кодом причины; передача файла остановлена. */
    private fun failed(message: ChatMessage, failure: MessageFailure): MessageFailure {
        core.parts.store.update(message.contactId, message.clientId.orEmpty()) {
            it.copy(
                delivery = MessageDelivery.FAILED,
                failureCode = failure.code,
                attachment = it.attachment?.copy(transfer = AttachmentTransfer.IDLE),
            )
        }
        AppLog.note("сообщения: не отправлено (${failure.code})")
        return failure
    }
}
