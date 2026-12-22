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
import chat.inly.messenger.models.messages.ChatPoll
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.async
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Отправка сообщений.
 *
 * @property core общая основа сообщений.
 * @property uploader загрузка файлов вложений.
 */
@Suppress("TooManyFunctions") // по функции на намерение MessageSender: текст, файл, повтор, таймер, стикер, опрос
internal class MessageSenderImpl(
    private val core: MessagesCore,
    private val uploader: AttachmentUploader,
) : MessageSender {
    /** Сохраняем время нажатия в самой фразе. Отправка продолжается при закрытии экрана. */
    override suspend fun sendArrival(text: String, contactId: String): MessageFailure? {
        if (text.isBlank() || contactId.isBlank()) return MessageFailure.REJECTED
        // Отдельное сообщение, без ссылки на ответ и без изменения поля набора.
        val row = outgoing(contactId, text, null, null, false)
        val time = Instant.ofEpochSecond(row.createdAt).atZone(ZoneId.systemDefault()).format(ARRIVAL_TIME)
        core.parts.store.insert(row.copy(text = "${text.trim()} · $time", arrival = true))
        return core.scope.async {
            core.parts.store.flush()
            deliver(row.id, contactId)
        }.await()
    }

    /** Текст: пустой не отправляется; черновик очищается, «печатает…» гаснет. */
    override suspend fun send(
        text: String,
        contactId: String,
        replyTo: String?,
        forwarded: Boolean,
        mentions: List<ChatMention>,
        linkPreview: LinkPreview?,
    ): MessageFailure? = sendText(text, contactId, replyTo, forwarded, mentions, linkPreview, deliverAt = null)

    /** Отложенный текст (C-0069): как обычный, с временем доставки. */
    override suspend fun sendLater(
        text: String,
        contactId: String,
        deliverAt: Long,
        replyTo: String?,
        mentions: List<ChatMention>,
        linkPreview: LinkPreview?,
    ): MessageFailure? = sendText(text, contactId, replyTo, false, mentions, linkPreview, deliverAt)

    /** Текст сейчас или в [deliverAt]. */
    @Suppress("LongParameterList") // поля запроса POST /v1/messages
    private suspend fun sendText(
        text: String,
        contactId: String,
        replyTo: String?,
        forwarded: Boolean,
        mentions: List<ChatMention>,
        linkPreview: LinkPreview?,
        deliverAt: Long?,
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
            .copy(mentions = marks, linkPreview = preview, deliverAt = deliverAt)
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
    ): MessageFailure? = sendFile(attachment, caption, contactId, replyTo, forwarded, linkPreview, deliverAt = null)

    /** Отложенное вложение (C-0069). */
    override suspend fun sendAttachmentLater(
        attachment: ChatAttachment,
        caption: String,
        contactId: String,
        deliverAt: Long,
        replyTo: String?,
    ): MessageFailure? = sendFile(attachment, caption, contactId, replyTo, false, null, deliverAt)

    /** Вложение сейчас или в [deliverAt]. */
    @Suppress("LongParameterList") // поля запроса POST /v1/messages
    private suspend fun sendFile(
        attachment: ChatAttachment,
        caption: String,
        contactId: String,
        replyTo: String?,
        forwarded: Boolean,
        linkPreview: LinkPreview?,
        deliverAt: Long?,
    ): MessageFailure? {
        // Подпись без пробелов по краям; пустая — без текста.
        val text = caption.trim().ifEmpty { null }
        val message = outgoing(contactId, text, attachment, replyTo, forwarded)
            .copy(linkPreview = linkPreview?.takeIf { it.fits(text) }, deliverAt = deliverAt)
        core.parts.store.insert(message)
        return deliver(message.id, contactId)
    }

    /** Перенос или «отправить сейчас» своего отложенного, уже принятого сервером (C-0069). */
    override suspend fun reschedule(messageId: String, contactId: String, deliverAt: Long?): MessageFailure? {
        // Отложенное, о котором знает сервер.
        val message = core.parts.store.message(contactId, messageId)
            ?.takeIf { it.outgoing && it.isScheduled && it.delivery == MessageDelivery.SENT }
            ?: return MessageFailure.NOT_FOUND
        return when (val reply = core.parts.backend.schedule(message.id, deliverAt)) {
            is BackendResult.Failure -> MessageFailure.from(reply.error)
            is BackendResult.Success -> {
                val sent = reply.value
                core.parts.store.update(contactId, message.id) {
                    if (sent.deliverAt != null) {
                        it.copy(deliverAt = sent.deliverAt, seq = sent.seq ?: it.seq)
                    } else {
                        // Отправлено сейчас: время и срок исчезающего — от сервера.
                        val at = sent.createdAt ?: core.now()
                        it.copy(deliverAt = null, seq = sent.seq ?: it.seq, createdAt = at, expiresAt = expiry(it, at))
                    }
                }
                null
            }
        }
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

    /** Покупка переживает перезапуск, не сбрасывает черновик и не получает таймер чата. */
    override suspend fun changeShopping(
        contactId: String,
        change: chat.inly.messenger.models.messages.ShoppingChange,
    ): MessageFailure? {
        if (!GroupChat.isGroup(contactId) || !change.valid) return MessageFailure.REJECTED
        // В очередь изменения идут без таймера и без текста чата.
        val message = outgoing(contactId, null, null, null, false).copy(shop = change, disappearS = null)
        core.parts.store.insert(message)
        core.parts.store.flush()
        return deliver(message.id, contactId)
    }

    override suspend fun sendSticker(
        sticker: ChatSticker,
        contactId: String,
        replyTo: String?,
        forwarded: Boolean,
        deliverAt: Long?,
    ): MessageFailure? {
        if (!sticker.isValid) return null
        val message = outgoing(contactId, sticker.emoji, null, replyTo, forwarded)
            .copy(sticker = sticker, deliverAt = deliverAt)
        core.parts.store.insert(message)
        return deliver(message.id, contactId)
    }

    /**
     * Своё сообщение с текстом [text] и опросом [poll] (C-0070): в ленту сразу, затем на сервер — как текст;
     * [deliverAt] — отложить.
     */
    internal suspend fun enqueue(contactId: String, text: String, poll: ChatPoll, deliverAt: Long?): MessageFailure? {
        val message = outgoing(contactId, text, null, null, false).copy(poll = poll, deliverAt = deliverAt)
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
            ?.takeIf { it.text != null || it.attachment != null || it.isService || it.shop != null }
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
            is MessageOutcome.Ok -> post(message, upload.value).also {
                // На диске остаётся и окончательный отказ, чтобы заново не отправить его после запуска.
                if (message.arrival) core.parts.store.flush()
            }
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
            poll = message.poll?.let { ChatPoll(it.question, it.options, it.multi, it.anon) },
            sticker = message.sticker,
            shop = message.shop,
            arrival = message.arrival,
            // Отложенное, чьё время уже подошло (повтор после сбоя), уходит сразу: сервер не принимает прошлое.
            deliverAt = message.deliverAt?.takeIf { it >= core.now() + MIN_LEAD_S },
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
                // Отложенное (C-0069) до доставки не исчезает; сервер без поля `deliver_at` — отправил сразу.
                deliverAt = sent.deliverAt,
                // Отсчёт исчезающего — от времени сервера; старый сервер без `created_at` — от времени телефона.
                expiresAt = if (sent.deliverAt != null) null else expiry(it, sent.createdAt ?: it.createdAt),
            )
        }
        // Вид вложения для журнала.
        val kind = message.attachment?.let { ", ${it.kind.wire}" }.orEmpty()
        AppLog.note("сообщения: отправлено (${message.text?.length ?: 0} знаков$kind)")
    }

    /** Когда исчезнет [message], отправленное в [at]; `null` — не исчезает. */
    private fun expiry(message: ChatMessage, at: Long): Long? = message.disappearS?.takeIf { it > 0 }?.let { at + it }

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

    /** Константы отправки. */
    private companion object {
        /** Отложенное ближе этого (секунды) уходит сразу: сервер принимает `deliver_at` не раньше чем через минуту. */
        const val MIN_LEAD_S = 60L

        /** Один формат на телефоне и десктопе, в часовом поясе отправителя. */
        val ARRIVAL_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
    }
}
