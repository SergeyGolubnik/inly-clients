/*
 * MessagesArchiveDto.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: описывает содержимое файла истории — курсор ленты и сообщения по чатам — и переводит его в модели
 * приложения и обратно. Состояние передачи вложения не хранится: после перезапуска оно всегда «не идёт».
 * Зачем: модели `:models` не знают о JSON, а файл должен пережить обновления приложения: неизвестные поля
 * пропускаются, новые — со значениями по умолчанию.
 * Связи: читает и пишет MessagesStore; формат закрепляет MessagesArchiveTest.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.e2e.AlbumDto
import chat.inly.messenger.services.e2e.ArrivalDto
import chat.inly.messenger.services.e2e.CalendarDto
import chat.inly.messenger.services.e2e.LinkPreviewDto
import chat.inly.messenger.services.e2e.LocationDto
import chat.inly.messenger.services.e2e.MentionDto
import chat.inly.messenger.services.e2e.ShoppingDto
import chat.inly.messenger.services.e2e.SosDto
import chat.inly.messenger.services.e2e.StickerDto
import chat.inly.messenger.services.e2e.StoredPollDto
import kotlinx.serialization.Serializable

/**
 * Вложение в файле истории.
 *
 * @property kind вид (`image | video | file | voice`).
 * @property mime тип содержимого.
 * @property size размер, байт.
 * @property name имя документа.
 * @property durationMs длительность, мс.
 * @property width ширина кадра.
 * @property height высота кадра.
 * @property localFile файл в папке вложений.
 * @property translatedFile файл переведённой речи.
 * @property serverId id на сервере.
 * @property available файл ещё лежит на сервере.
 * @property videoNote видеокружок (C-0054).
 * @property stickerEmoji эмодзи своего стикера (C-0126).
 */
@Serializable
internal data class StoredAttachment(
    val kind: String,
    val mime: String,
    val size: Long = 0,
    val name: String? = null,
    val durationMs: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val localFile: String? = null,
    val translatedFile: String? = null,
    val serverId: String? = null,
    val available: Boolean = false,
    val videoNote: Boolean = false,
    val stickerEmoji: String? = null,
) {
    /** Вложение модели; неизвестный вид — `null`. */
    fun toModel(): ChatAttachment? = AttachmentKind.fromWire(kind)?.let { parsed ->
        ChatAttachment(
            kind = parsed,
            mime = mime,
            size = size,
            name = name,
            durationMs = durationMs,
            width = width,
            height = height,
            localFile = localFile,
            translatedFile = translatedFile,
            serverId = serverId,
            available = available,
            videoNote = videoNote,
            stickerEmoji = stickerEmoji,
        )
    }

    /** Запись вложения из модели. */
    companion object {
        /** Запись по вложению [model]. */
        fun of(model: ChatAttachment): StoredAttachment = StoredAttachment(
            kind = model.kind.wire,
            mime = model.mime,
            size = model.size,
            name = model.name,
            durationMs = model.durationMs,
            width = model.width,
            height = model.height,
            localFile = model.localFile,
            translatedFile = model.translatedFile,
            serverId = model.serverId,
            available = model.available,
            videoNote = model.videoNote,
            stickerEmoji = model.stickerEmoji,
        )
    }
}

/**
 * Сообщение в файле истории; значения полей — как у ChatMessage.
 *
 * @property id id сообщения.
 * @property clientId ключ идемпотентности.
 * @property contactId контакт.
 * @property outgoing своё.
 * @property text оригинал.
 * @property translatedText колонка перевода: остаётся до H-0005, модель его не знает, пишется `null`.
 * @property translatedTo колонка языка перевода: остаётся до H-0005, пишется `null`.
 * @property sourceLanguage язык оригинала.
 * @property targetLanguage язык собеседника.
 * @property replyTo ответ на.
 * @property forwarded переслано.
 * @property createdAt создано.
 * @property editedAt изменено.
 * @property deleted удалено у всех.
 * @property deliveredAt доставлено.
 * @property readAt прочитано.
 * @property reactionMine моя реакция.
 * @property reactionPeer реакция собеседника.
 * @property delivery состояние отправки: `sending | sent | failed`.
 * @property failureCode код отказа.
 * @property seq курсор ленты.
 * @property attachment вложение.
 * @property senderMemberId группа (C-0051): отправитель.
 * @property senderName группа: имя отправителя из содержимого.
 * @property memberReactions группа: реакции участников.
 * @property mentions группа (C-0052): упоминания в тексте.
 * @property disappearS срок исчезающего, секунды (C-0068).
 * @property expiresAt когда исчезает, секунды Unix.
 * @property disappearSet сервисная строка таймера: новый срок.
 * @property deliverAt отложенное своё (C-0069): время доставки.
 * @property poll опрос группы с голосами (C-0070).
 * @property sticker стикер (C-0072).
 * @property shop тихое изменение списка покупок группы (C-0112).
 * @property cal тихое изменение календаря группы (C-0115).
 * @property alb тихое изменение альбома группы (C-0116).
 * @property arrivalMark карточка «Я дома / доехал» (C-0121).
 * @property location геопозиция (C-0118).
 * @property sos SOS или отбой (C-0117).
 * @property arrival локальный признак быстрой фразы, запрещает отправку без шифрования при повторе.
 */
@Serializable
internal data class StoredMessage(
    val id: String,
    val clientId: String? = null,
    val contactId: String,
    val outgoing: Boolean,
    val text: String? = null,
    val translatedText: String? = null,
    val translatedTo: String? = null,
    val sourceLanguage: String? = null,
    val targetLanguage: String? = null,
    val replyTo: String? = null,
    val forwarded: Boolean = false,
    val createdAt: Long,
    val editedAt: Long? = null,
    val deleted: Boolean = false,
    val deliveredAt: Long? = null,
    val readAt: Long? = null,
    val reactionMine: String? = null,
    val reactionPeer: String? = null,
    val delivery: String = DELIVERY_SENT,
    val failureCode: String? = null,
    val seq: Long? = null,
    val attachment: StoredAttachment? = null,
    val senderMemberId: String? = null,
    val senderName: String? = null,
    val memberReactions: Map<String, String> = emptyMap(),
    val mentions: List<MentionDto> = emptyList(),
    val linkPreview: LinkPreviewDto? = null,
    val disappearS: Int? = null,
    val expiresAt: Long? = null,
    val disappearSet: Int? = null,
    val deliverAt: Long? = null,
    val poll: StoredPollDto? = null,
    val sticker: StickerDto? = null,
    val shop: ShoppingDto? = null,
    val cal: CalendarDto? = null,
    val alb: AlbumDto? = null,
    val arrival: Boolean = false,
    val arrivalMark: ArrivalDto? = null,
    val location: LocationDto? = null,
    val sos: SosDto? = null,
) {
    /** Сообщение модели. Отправка, прерванная перезапуском, считается «не отправлено»: повтор — тем же `client_id`. */
    fun toModel(): ChatMessage = ChatMessage(
        id = id,
        clientId = clientId,
        contactId = contactId,
        outgoing = outgoing,
        text = text,
        sourceLanguage = sourceLanguage,
        targetLanguage = targetLanguage,
        replyTo = replyTo,
        forwarded = forwarded,
        createdAt = createdAt,
        editedAt = editedAt,
        deleted = deleted,
        deliveredAt = deliveredAt,
        readAt = readAt,
        reactionMine = reactionMine,
        reactionPeer = reactionPeer,
        delivery = when (delivery) {
            DELIVERY_SENT -> MessageDelivery.SENT
            else -> MessageDelivery.FAILED
        },
        failureCode = failureCode ?: if (delivery == DELIVERY_SENT) null else MessageFailure.NETWORK.code,
        seq = seq,
        attachment = attachment?.toModel(),
        senderMemberId = senderMemberId,
        senderName = senderName,
        memberReactions = memberReactions,
        mentions = mentions.map { it.model() },
        linkPreview = linkPreview?.model(),
        disappearS = disappearS,
        expiresAt = expiresAt,
        disappearSet = disappearSet,
        deliverAt = deliverAt,
        poll = poll?.model(),
        sticker = sticker?.model(),
        shop = shop?.model(),
        cal = cal?.model(),
        alb = alb?.model(),
        arrival = arrival,
        arrivalMark = arrivalMark?.model(),
        location = location?.model(),
        sos = sos?.model(),
    )

    /** Запись сообщения из модели. */
    companion object {
        /** Состояние «принято сервером». */
        const val DELIVERY_SENT = "sent"

        /** Состояние «не отправлено». */
        const val DELIVERY_FAILED = "failed"

        /** Запись по сообщению [model]; «отправляется» пишется как «не отправлено». */
        fun of(model: ChatMessage): StoredMessage = StoredMessage(
            id = model.id,
            clientId = model.clientId,
            contactId = model.contactId,
            outgoing = model.outgoing,
            text = model.text,
            // Колонки translated_text и translated_to остаются до H-0005: перевода в модели нет (ADR-025).
            translatedText = null,
            translatedTo = null,
            sourceLanguage = model.sourceLanguage,
            targetLanguage = model.targetLanguage,
            replyTo = model.replyTo,
            forwarded = model.forwarded,
            createdAt = model.createdAt,
            editedAt = model.editedAt,
            deleted = model.deleted,
            deliveredAt = model.deliveredAt,
            readAt = model.readAt,
            reactionMine = model.reactionMine,
            reactionPeer = model.reactionPeer,
            delivery = if (model.delivery == MessageDelivery.SENT) DELIVERY_SENT else DELIVERY_FAILED,
            failureCode = model.failureCode,
            seq = model.seq,
            attachment = model.attachment?.let(StoredAttachment::of),
            senderMemberId = model.senderMemberId,
            senderName = model.senderName,
            memberReactions = model.memberReactions,
            mentions = MentionDto.of(model.mentions).orEmpty(),
            linkPreview = model.linkPreview?.let(LinkPreviewDto::of),
            disappearS = model.disappearS,
            expiresAt = model.expiresAt,
            disappearSet = model.disappearSet,
            deliverAt = model.deliverAt,
            poll = model.poll?.let(StoredPollDto::of),
            sticker = model.sticker?.let(StickerDto::of),
            shop = model.shop?.let(ShoppingDto::of),
            cal = model.cal?.let(CalendarDto::of),
            alb = model.alb?.let(AlbumDto::of),
            arrival = model.arrival,
            arrivalMark = model.arrivalMark?.let(ArrivalDto::of),
            location = model.location?.let(LocationDto::of),
            sos = model.sos?.let(SosDto::of),
        )
    }
}

/**
 * Содержимое файла истории.
 *
 * @property cursor курсор ленты сервера.
 * @property chats сообщения по id контакта, старые первыми.
 */
@Serializable
internal data class MessagesArchive(val cursor: Long = 0, val chats: Map<String, List<StoredMessage>> = emptyMap())
