/*
 * MessageDto.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: описывает тела и ответы маршрутов сообщений (`POST|GET /v1/messages`, квитанции, правка, реакция,
 * закреп) и запись ленты с вложением.
 * Зачем: имена полей — байт в байт как в контракте (GlassesVoice `backend/API.md`, «Сообщения»); форму проверяют
 * тесты по фикстурам `messages.request`, `messages.response`, `messages.feed`.
 * Связи: разбирает и собирает HttpMessagesBackend; в доменные типы превращают `toItem()` и `toSent()`.
 */

package chat.inly.messenger.services.backend.dto

import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.services.e2e.SealedMessagesBackend
import chat.inly.messenger.services.messages.MessageFeedItem
import chat.inly.messenger.services.messages.SentMessage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Вложение в записи ленты.
 *
 * @property id id вложения на сервере.
 * @property kind вид: `image | video | file | voice`.
 * @property mime тип содержимого.
 * @property name имя документа.
 * @property size размер, байт.
 * @property durationMs длительность, мс.
 * @property width ширина кадра.
 * @property height высота кадра.
 * @property available файл ещё лежит на сервере.
 */
@Serializable
internal data class FeedAttachmentDto(
    val id: String,
    val kind: String,
    val mime: String,
    val name: String? = null,
    val size: Long = 0,
    @SerialName("duration_ms") val durationMs: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val available: Boolean = false,
    val encrypted: Boolean = false,
) {
    /** Вложение модели; неизвестный вид — `null`. */
    fun toAttachment(): ChatAttachment? = AttachmentKind.fromWire(kind)?.let { parsed ->
        ChatAttachment(
            kind = parsed,
            mime = mime,
            size = size,
            name = name,
            durationMs = durationMs,
            width = width,
            height = height,
            serverId = id.lowercase(),
            available = available,
        )
    }
}

/**
 * Реакции в записи ленты.
 *
 * @property mine моя реакция.
 * @property peer реакция собеседника.
 */
@Serializable
internal data class ReactionsDto(
    val mine: String? = null,
    val peer: String? = null,
    val members: Map<String, String> = emptyMap(),
)

/**
 * Запись ленты сообщений.
 *
 * @property id id сообщения.
 * @property seq курсор ленты.
 * @property contactId контакт; `null` — контакта у меня нет.
 * @property direction `in` — чужое, `out` — своё.
 * @property clientId `client_id` своего сообщения.
 * @property text тело чужого (до квитанции).
 * @property srcLang язык оригинала.
 * @property dstLang язык получателя на момент отправки.
 * @property replyTo id сообщения, на которое ответ.
 * @property forwarded переслано.
 * @property createdAt создано, секунды Unix.
 * @property editedAt изменено, секунды Unix.
 * @property deleted удалено у всех.
 * @property deliveredAt доставлено, секунды Unix.
 * @property readAt прочитано, секунды Unix.
 * @property reactions реакции.
 * @property pinned общий закреп; `null` — сервер без закрепа.
 * @property attachment вложение.
 * @property deliverAt своё отложенное до доставки (C-0069).
 */
@Serializable
internal data class FeedItemDto(
    val id: String,
    val seq: Long,
    @SerialName("contact_id") val contactId: String? = null,
    val direction: String = "in",
    @SerialName("client_id") val clientId: String? = null,
    val text: String? = null,
    @SerialName("src_lang") val srcLang: String? = null,
    @SerialName("dst_lang") val dstLang: String? = null,
    @SerialName("reply_to") val replyTo: String? = null,
    val forwarded: Boolean = false,
    @SerialName("created_at") val createdAt: Long? = null,
    @SerialName("edited_at") val editedAt: Long? = null,
    val deleted: Boolean = false,
    @SerialName("delivered_at") val deliveredAt: Long? = null,
    @SerialName("read_at") val readAt: Long? = null,
    val reactions: ReactionsDto = ReactionsDto(),
    val pinned: Boolean? = null,
    val attachment: FeedAttachmentDto? = null,
    val envelope: EnvelopeInDto? = null,
    @SerialName("group_id") val groupId: String? = null,
    @SerialName("sender_member_id") val senderMemberId: String? = null,
    @SerialName("deliver_at") val deliverAt: Long? = null,
) {
    /** Запись ленты модели приложения; [now] — время, если сервер не прислал `created_at`. */
    fun toItem(now: Long): MessageFeedItem = MessageFeedItem(
        id = id.lowercase(),
        seq = seq,
        // Группа (C-0051): ключ чата — `g:<group_id>`, история и слияние те же.
        contactId = groupId?.let { GroupChat.key(it) } ?: contactId?.lowercase(),
        outgoing = direction == DIRECTION_OUT,
        clientId = clientId,
        text = if (sealedForOthers()) SealedMessagesBackend.unreadable() else text,
        sourceLanguage = srcLang,
        targetLanguage = dstLang,
        replyTo = replyTo?.lowercase(),
        forwarded = forwarded,
        createdAt = createdAt ?: now,
        editedAt = editedAt,
        deleted = deleted,
        deliveredAt = deliveredAt,
        readAt = readAt,
        reactionMine = reactions.mine,
        reactionPeer = reactions.peer,
        pinned = pinned,
        attachment = attachment?.toAttachment()?.let { if (sealedForOthers()) it.copy(available = false) else it },
        envelope = envelope,
        senderMemberId = senderMemberId?.lowercase(),
        memberReactions = reactions.members,
        deliverAt = deliverAt.takeIf { direction == DIRECTION_OUT },
    )

    /**
     * Зашифровано не для этого устройства (C-0060): конверта нет, а тело — шифротекст или стёрто (E2E_ONLY).
     * Так приходят сообщения, отправленные до регистрации ключей устройства (десктоп привязан раньше, чем получил E2E).
     * Файл не скачиваем: без ключа это шифротекст.
     * Только входящие (ERR-0077): своё сервер возвращает отправителю без тела и конверта — текст у него локальный,
     * заглушка затирала его («Не удалось расшифровать» на собственных сообщениях).
     */
    private fun sealedForOthers(): Boolean = direction != DIRECTION_OUT && envelope == null && !deleted &&
        (attachment?.encrypted == true || (text == null && attachment == null))

    /** Значения записи. */
    private companion object {
        /** Направление «своё». */
        const val DIRECTION_OUT = "out"
    }
}

/**
 * Ответ `GET /v1/messages`.
 *
 * @property messages записи порции.
 * @property next новый курсор.
 * @property more есть ещё порции.
 */
@Serializable
internal data class FeedResponseDto(
    val messages: List<FeedItemDto> = emptyList(),
    val next: Long = 0,
    val more: Boolean = false,
)

/**
 * Тело `POST /v1/messages`.
 *
 * @property clientId ключ идемпотентности.
 * @property contactId контакт.
 * @property text текст или подпись.
 * @property lang язык оригинала.
 * @property replyTo id сообщения, на которое ответ.
 * @property forwarded переслано.
 * @property attachmentId id загруженного вложения.
 * @property mentions группа (C-0052): member_id упомянутых и автора reply_to — пуш сквозь «без звука».
 * @property deliverAt отложенное (C-0069, ADR-076): время доставки, секунды Unix; `null` — сразу.
 */
@Serializable
internal data class SendRequestDto(
    @SerialName("client_id") val clientId: String,
    @SerialName("contact_id") val contactId: String? = null,
    val text: String? = null,
    val lang: String? = null,
    @SerialName("reply_to") val replyTo: String? = null,
    val forwarded: Boolean = false,
    @SerialName("attachment_id") val attachmentId: String? = null,
    val envelopes: List<EnvelopeOutDto>? = null,
    @SerialName("group_id") val groupId: String? = null,
    val mentions: List<String>? = null,
    @SerialName("deliver_at") val deliverAt: Long? = null,
    val silent: Boolean? = null,
    val only: List<String>? = null,
    val sos: String? = null,
)

/**
 * Ответ `POST /v1/messages`.
 *
 * @property id id сообщения на сервере.
 * @property seq курсор ленты.
 * @property dstLang язык получателя.
 * @property createdAt время сервера: от него отсчитывается срок исчезающего (C-0068).
 * @property deliverAt отложенное (C-0069): когда сервер его отправит.
 */
@Serializable
internal data class SendResponseDto(
    val id: String,
    val seq: Long? = null,
    @SerialName("dst_lang") val dstLang: String? = null,
    @SerialName("created_at") val createdAt: Long? = null,
    @SerialName("deliver_at") val deliverAt: Long? = null,
) {
    /** Итог отправки модели. */
    fun toSent(): SentMessage =
        SentMessage(
            id = id.lowercase(),
            seq = seq,
            targetLanguage = dstLang,
            createdAt = createdAt,
            deliverAt = deliverAt,
        )
}

/**
 * Тело квитанции.
 *
 * @property ids id сообщений.
 * @property read ещё и прочитано.
 * @property seq курсор ленты: тело стирается, если его версия не новее.
 */
@Serializable
internal data class AckRequestDto(val ids: List<String>, val read: Boolean, val seq: Long? = null)

/**
 * Ответ на действия над сообщением, из которого нужен только успех: правка, удаление, реакция, закреп, квитанция.
 * Поля сервера пропускаются.
 */
@Serializable
internal class ActionResponseDto

/**
 * Тело правки.
 *
 * @property text новый текст.
 */
@Serializable
internal data class EditRequestDto(val text: String? = null, val envelopes: List<EnvelopeOutDto>? = null)

/**
 * Тело закрепа.
 *
 * @property pinned закрепить или открепить.
 */
@Serializable
internal data class PinRequestDto(val pinned: Boolean)

/**
 * Конверт для этого устройства в записи ленты (C-0049, protocol/e2e.md).
 *
 * @property type `prekey` | `whisper`.
 * @property body шифротекст libsignal, base64.
 * @property senderDeviceNo номер устройства отправителя в его учётной записи.
 */
@Serializable
internal data class EnvelopeInDto(
    val type: String,
    val body: String,
    @SerialName("sender_device_no") val senderDeviceNo: Int,
)

/**
 * Конверт отправки: на одно устройство собеседника (`peer`) или моё другое (`self`).
 *
 * @property to `peer` | `self`.
 * @property deviceNo номер устройства.
 * @property type `prekey` | `whisper`.
 * @property body шифротекст libsignal, base64.
 */
@Serializable
internal data class EnvelopeOutDto(
    val to: String,
    @SerialName("device_no") val deviceNo: Int,
    val type: String,
    val body: String,
    @SerialName("member_id") val memberId: String? = null,
)

/**
 * Запрос повторной отправки к этому устройству (C-0064, e2e.md § Самовосстановление).
 *
 * @property messageId сообщение.
 * @property clientId его client_id.
 * @property contactId чат (мой контакт).
 * @property to `peer` — устройство собеседника, `self` — моё другое.
 * @property deviceNo номер устройства, которое не расшифровало.
 */
@Serializable
internal data class RetryRequestDto(
    @SerialName("message_id") val messageId: String,
    @SerialName("client_id") val clientId: String,
    @SerialName("contact_id") val contactId: String? = null,
    val to: String,
    @SerialName("device_no") val deviceNo: Int,
    @SerialName("group_id") val groupId: String? = null,
    @SerialName("member_id") val memberId: String? = null,
)

/** Ответ `GET /v1/messages/retries`. */
@Serializable
internal data class RetriesResponseDto(val retries: List<RetryRequestDto> = emptyList())

/** Ответ `POST /v1/messages/{id}/retry`. */
@Serializable
internal data class RetryQueuedDto(val queued: Boolean = false)

/**
 * Адресат без нового конверта (переотправить нечем).
 *
 * @property to `peer` | `self`.
 * @property deviceNo номер устройства.
 */
@Serializable
internal data class RetryTargetDto(
    val to: String,
    @SerialName("device_no") val deviceNo: Int,
    @SerialName("member_id") val memberId: String? = null,
)

/** Тело `POST /v1/messages/{id}/reseal`. */
@Serializable
internal data class ResealRequestDto(val envelopes: List<EnvelopeOutDto>, val skip: List<RetryTargetDto> = emptyList())
