/*
 * MessageRow.kt
 * Inly Android · Services · Сообщения · Хранилище истории
 *
 * Что делает: описывает строку таблицы `messages` — одно сообщение чата со всеми полями и плоско разложенным
 * вложением (колонки `att_*`) — и переводит её в `StoredMessage` и обратно без потерь.
 * Зачем: Room хранит историю построчно (ADR-045), поэтому каждое поле сообщения — колонка, а не JSON внутри строки;
 * `att_kind == null` значит «вложения нет», остальные `att_*` тогда пустые.
 * Связи: таблица HistoryDatabase, читает и пишет HistoryDao, переводит RoomHistoryStorage; поля — как у StoredMessage.
 */

package chat.inly.messenger.services.messages.history

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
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
import chat.inly.messenger.services.messages.StoredAttachment
import chat.inly.messenger.services.messages.StoredMessage
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Строка сообщения в базе.
 *
 * @property contactId контакт: первая половина ключа строки.
 * @property id id сообщения: вторая половина ключа строки.
 * @property clientId ключ идемпотентности отправки.
 * @property outgoing своё сообщение.
 * @property text оригинал.
 * @property translatedText перевод.
 * @property translatedTo язык перевода.
 * @property sourceLanguage язык оригинала.
 * @property targetLanguage язык собеседника.
 * @property replyTo id сообщения, на которое отвечают.
 * @property forwarded переслано.
 * @property createdAt создано, секунды Unix: по нему идёт порядок в чате.
 * @property editedAt изменено.
 * @property deleted удалено у всех.
 * @property deliveredAt доставлено.
 * @property readAt прочитано.
 * @property reactionMine моя реакция.
 * @property reactionPeer реакция собеседника.
 * @property delivery состояние отправки: `sent | failed`.
 * @property failureCode код отказа отправки.
 * @property seq курсор ленты сервера.
 * @property attKind вид вложения; `null` — вложения нет.
 * @property attMime тип содержимого вложения.
 * @property attSize размер вложения, байт.
 * @property attName имя документа.
 * @property attDurationMs длительность записи, мс.
 * @property attWidth ширина кадра.
 * @property attHeight высота кадра.
 * @property attLocalFile файл в папке вложений на телефоне.
 * @property attTranslatedFile файл переведённой речи.
 * @property attServerId id вложения на сервере.
 * @property attAvailable файл ещё лежит на сервере.
 * @property attVideoNote вложение — видеокружок (C-0054).
 * @property disappearS срок исчезающего, секунды (C-0068).
 * @property expiresAt когда исчезает, секунды Unix; по нему чистильщик стирает строку.
 * @property disappearSet сервисная строка «таймер изменён»: новый срок; `null` — обычное сообщение.
 * @property deliverAt отложенное своё (C-0069): время доставки; `null` — отправлено.
 * @property poll опрос группы с голосами (C-0070) — JSON `{q, o, multi, anon, votes, closed}`.
 * @property shop тихое изменение списка покупок группы (C-0112).
 * @property cal тихое изменение календаря группы (C-0115).
 * @property alb тихое изменение альбома группы (C-0116).
 * @property arrival локальный признак быстрой фразы, запрещает отправку без шифрования при повторе.
 * @property arrivalMark отметка «Я дома / доехал» — JSON (C-0121).
 * @property location геопозиция — JSON, у завершённой без координат (C-0118).
 * @property sos SOS или отбой — JSON (C-0117).
 */
@Entity(tableName = "messages", primaryKeys = ["contact_id", "id"], indices = [Index("contact_id", "created_at")])
internal data class MessageRow(
    @ColumnInfo(name = "contact_id") val contactId: String,
    @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "client_id") val clientId: String?,
    @ColumnInfo(name = "outgoing") val outgoing: Boolean,
    @ColumnInfo(name = "text") val text: String?,
    @ColumnInfo(name = "translated_text") val translatedText: String?,
    @ColumnInfo(name = "translated_to") val translatedTo: String?,
    @ColumnInfo(name = "source_language") val sourceLanguage: String?,
    @ColumnInfo(name = "target_language") val targetLanguage: String?,
    @ColumnInfo(name = "reply_to") val replyTo: String?,
    @ColumnInfo(name = "forwarded") val forwarded: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "edited_at") val editedAt: Long?,
    @ColumnInfo(name = "deleted") val deleted: Boolean,
    @ColumnInfo(name = "delivered_at") val deliveredAt: Long?,
    @ColumnInfo(name = "read_at") val readAt: Long?,
    @ColumnInfo(name = "reaction_mine") val reactionMine: String?,
    @ColumnInfo(name = "reaction_peer") val reactionPeer: String?,
    @ColumnInfo(name = "delivery") val delivery: String,
    @ColumnInfo(name = "failure_code") val failureCode: String?,
    @ColumnInfo(name = "seq") val seq: Long?,
    @ColumnInfo(name = "att_kind") val attKind: String?,
    @ColumnInfo(name = "att_mime") val attMime: String?,
    @ColumnInfo(name = "att_size") val attSize: Long,
    @ColumnInfo(name = "att_name") val attName: String?,
    @ColumnInfo(name = "att_duration_ms") val attDurationMs: Int?,
    @ColumnInfo(name = "att_width") val attWidth: Int?,
    @ColumnInfo(name = "att_height") val attHeight: Int?,
    @ColumnInfo(name = "att_local_file") val attLocalFile: String?,
    @ColumnInfo(name = "att_translated_file") val attTranslatedFile: String?,
    @ColumnInfo(name = "att_server_id") val attServerId: String?,
    @ColumnInfo(name = "att_available") val attAvailable: Boolean,
    @ColumnInfo(name = "sender_member_id") val senderMemberId: String? = null,
    @ColumnInfo(name = "sender_name") val senderName: String? = null,
    @ColumnInfo(name = "member_reactions") val memberReactions: String? = null,
    @ColumnInfo(name = "mentions") val mentions: String? = null,
    @ColumnInfo(name = "link_preview") val linkPreview: String? = null,
    @ColumnInfo(name = "att_video_note", defaultValue = "0") val attVideoNote: Boolean = false,
    @ColumnInfo(name = "att_sticker") val attSticker: String? = null,
    @ColumnInfo(name = "disappear_s") val disappearS: Int? = null,
    @ColumnInfo(name = "expires_at") val expiresAt: Long? = null,
    @ColumnInfo(name = "disappear_set") val disappearSet: Int? = null,
    @ColumnInfo(name = "deliver_at") val deliverAt: Long? = null,
    @ColumnInfo(name = "poll") val poll: String? = null,
    @ColumnInfo(name = "shop") val shop: String? = null,
    @ColumnInfo(name = "arrival", defaultValue = "0") val arrival: Boolean = false,
    @ColumnInfo(name = "sticker") val sticker: String? = null,
    @ColumnInfo(name = "cal") val cal: String? = null,
    @ColumnInfo(name = "alb") val alb: String? = null,
    @ColumnInfo(name = "arrival_mark") val arrivalMark: String? = null,
    @ColumnInfo(name = "location") val location: String? = null,
    @ColumnInfo(name = "sos") val sos: String? = null,
) {
    /** Запись истории, из которой строка получена. */
    fun toStored(): StoredMessage = StoredMessage(
        id = id,
        clientId = clientId,
        contactId = contactId,
        outgoing = outgoing,
        text = text,
        translatedText = translatedText,
        translatedTo = translatedTo,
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
        delivery = delivery,
        failureCode = failureCode,
        seq = seq,
        attachment = attachment(),
        senderMemberId = senderMemberId,
        senderName = senderName,
        memberReactions = memberReactions?.let(::decodeReactions).orEmpty(),
        mentions = mentions?.let(::decodeMentions).orEmpty(),
        linkPreview = linkPreview?.let(::decodeLinkPreview),
        disappearS = disappearS,
        expiresAt = expiresAt,
        disappearSet = disappearSet,
        deliverAt = deliverAt,
        poll = poll?.let(::decodePoll),
        sticker = sticker?.let(::decodeSticker),
        shop = shop?.let { runCatching { POLL_JSON.decodeFromString(ShoppingDto.serializer(), it) }.getOrNull() },
        cal = cal?.let { runCatching { POLL_JSON.decodeFromString(CalendarDto.serializer(), it) }.getOrNull() },
        alb = alb?.let { runCatching { POLL_JSON.decodeFromString(AlbumDto.serializer(), it) }.getOrNull() },
        arrival = arrival,
        arrivalMark = arrivalMark?.let { decodeColumn(ArrivalDto.serializer(), it) },
        location = location?.let { decodeColumn(LocationDto.serializer(), it) },
        sos = sos?.let { decodeColumn(SosDto.serializer(), it) },
    )

    /** Вложение строки; `null` — вида нет, значит и вложения нет. */
    private fun attachment(): StoredAttachment? {
        // Вид вложения: его отсутствие и означает «вложения нет».
        val kind: String = attKind ?: return null
        return StoredAttachment(
            kind = kind,
            mime = attMime.orEmpty(),
            size = attSize,
            name = attName,
            durationMs = attDurationMs,
            width = attWidth,
            height = attHeight,
            localFile = attLocalFile,
            translatedFile = attTranslatedFile,
            serverId = attServerId,
            available = attAvailable,
            videoNote = attVideoNote,
            stickerEmoji = attSticker,
        )
    }

    /** Значения строки. */
    companion object {
        /** Строка по записи истории [message]; вложение раскладывается по колонкам `att_*`. */
        fun of(message: StoredMessage): MessageRow {
            // Вложение записи; `null` — колонки вложения пустые.
            val attachment = message.attachment
            return MessageRow(
                contactId = message.contactId,
                id = message.id,
                clientId = message.clientId,
                outgoing = message.outgoing,
                text = message.text,
                translatedText = message.translatedText,
                translatedTo = message.translatedTo,
                sourceLanguage = message.sourceLanguage,
                targetLanguage = message.targetLanguage,
                replyTo = message.replyTo,
                forwarded = message.forwarded,
                createdAt = message.createdAt,
                editedAt = message.editedAt,
                deleted = message.deleted,
                deliveredAt = message.deliveredAt,
                readAt = message.readAt,
                reactionMine = message.reactionMine,
                reactionPeer = message.reactionPeer,
                delivery = message.delivery,
                failureCode = message.failureCode,
                seq = message.seq,
                attKind = attachment?.kind,
                attMime = attachment?.mime,
                attSize = attachment?.size ?: 0L,
                attName = attachment?.name,
                attDurationMs = attachment?.durationMs,
                attWidth = attachment?.width,
                attHeight = attachment?.height,
                attLocalFile = attachment?.localFile,
                attTranslatedFile = attachment?.translatedFile,
                attServerId = attachment?.serverId,
                attAvailable = attachment?.available ?: false,
                attVideoNote = attachment?.videoNote ?: false,
                attSticker = attachment?.stickerEmoji,
                senderMemberId = message.senderMemberId,
                senderName = message.senderName,
                memberReactions = message.memberReactions.takeIf { it.isNotEmpty() }?.let(::encodeReactions),
                mentions = message.mentions.takeIf { it.isNotEmpty() }?.let(::encodeMentions),
                linkPreview = message.linkPreview?.let(::encodeLinkPreview),
                disappearS = message.disappearS,
                expiresAt = message.expiresAt,
                disappearSet = message.disappearSet,
                deliverAt = message.deliverAt,
                poll = message.poll?.let(::encodePoll),
                sticker = message.sticker?.let(::encodeSticker),
                shop = message.shop?.let { POLL_JSON.encodeToString(ShoppingDto.serializer(), it) },
                cal = message.cal?.let { POLL_JSON.encodeToString(CalendarDto.serializer(), it) },
                alb = message.alb?.let { POLL_JSON.encodeToString(AlbumDto.serializer(), it) },
                arrival = message.arrival,
                arrivalMark = message.arrivalMark?.let { POLL_JSON.encodeToString(ArrivalDto.serializer(), it) },
                location = message.location?.let { POLL_JSON.encodeToString(LocationDto.serializer(), it) },
                sos = message.sos?.let { POLL_JSON.encodeToString(SosDto.serializer(), it) },
            )
        }
    }
}

/** Реакции участников группы в колонке `member_reactions` — JSON-объект `member_id → эмодзи`. */
private val REACTIONS = MapSerializer(String.serializer(), String.serializer())

private fun encodeReactions(map: Map<String, String>): String = Json.encodeToString(REACTIONS, map)

private fun decodeReactions(text: String): Map<String, String>? =
    runCatching { Json.decodeFromString(REACTIONS, text) }.getOrNull()

/** Упоминания группы в колонке `mentions` — JSON-массив `[{id, o, l}]` (C-0052). */
private val MENTIONS = ListSerializer(MentionDto.serializer())

private fun encodeMentions(list: List<MentionDto>): String = Json.encodeToString(MENTIONS, list)

private fun decodeMentions(text: String): List<MentionDto>? =
    runCatching { Json.decodeFromString(MENTIONS, text) }.getOrNull()

/** Превью ссылки в колонке `link_preview` — JSON `{u, t, d, s, img}` (C-0053). */
private fun encodeLinkPreview(preview: LinkPreviewDto): String =
    Json.encodeToString(LinkPreviewDto.serializer(), preview)

private fun decodeLinkPreview(text: String): LinkPreviewDto? =
    runCatching { Json.decodeFromString(LinkPreviewDto.serializer(), text) }.getOrNull()

/** Опрос в колонке `poll` — JSON с голосами (C-0070). */
private val POLL_JSON = Json { ignoreUnknownKeys = true }

private fun encodePoll(poll: StoredPollDto): String = POLL_JSON.encodeToString(StoredPollDto.serializer(), poll)

private fun decodePoll(text: String): StoredPollDto? =
    runCatching { POLL_JSON.decodeFromString(StoredPollDto.serializer(), text) }.getOrNull()

/** Поле из JSON-колонки `arrival_mark` (C-0121) или `location` (C-0118); испорченное — без карточки, текст есть. */
private fun <T> decodeColumn(serializer: KSerializer<T>, text: String): T? =
    runCatching { POLL_JSON.decodeFromString(serializer, text) }.getOrNull()

/** Стикер в колонке `sticker` — JSON `{p, i, e}` (C-0072). */
private fun encodeSticker(sticker: StickerDto): String = POLL_JSON.encodeToString(StickerDto.serializer(), sticker)

private fun decodeSticker(text: String): StickerDto? =
    runCatching { POLL_JSON.decodeFromString(StickerDto.serializer(), text) }.getOrNull()
