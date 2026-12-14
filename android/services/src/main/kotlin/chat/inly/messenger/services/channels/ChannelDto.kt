/*
 * ChannelDto.kt
 * Inly Android · Services · Каналы
 *
 * Что делает: тела запросов и ответов `/v1/channels/…` (protocol/channels.md, openapi.yaml) и содержимое
 * поста (открытый текст до шифра), ключи эпох в `channel_key` и в пакете истории.
 * Зачем: один формат с сервером и iOS.
 * Связи: HttpChannelsBackend, ChannelService, SealedMessagesBackend (`ks`).
 */

package chat.inly.messenger.services.channels

import chat.inly.messenger.services.e2e.AttachmentKey
import chat.inly.messenger.services.e2e.LinkPreviewDto
import chat.inly.messenger.services.e2e.StickerDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Пост или комментарий (`ChannelPost`). */
@Serializable
internal data class ChannelPostDto(
    val id: String,
    @SerialName("client_id") val clientId: String,
    val num: Long = 0,
    val seq: Long = 0,
    @SerialName("author_member_id") val authorMemberId: String,
    @SerialName("parent_id") val parentId: String? = null,
    val ep: Int = 0,
    val body: String? = null,
    @SerialName("attachment_ids") val attachmentIds: List<String> = emptyList(),
    @SerialName("created_at") val createdAt: Long = 0,
    @SerialName("edited_at") val editedAt: Long? = null,
    @SerialName("deleted_at") val deletedAt: Long? = null,
    val pinned: Boolean = false,
    @SerialName("comment_count") val commentCount: Int = 0,
    val views: Int = 0,
    val reactions: ChannelReactionsDto = ChannelReactionsDto(),
)

/** Реакции поста: счётчики по эмодзи и моя. */
@Serializable
internal data class ChannelReactionsDto(val counts: Map<String, Int> = emptyMap(), val mine: String? = null)

/** Ответ `GET /v1/channels/{id}/posts`. */
@Serializable
internal data class ChannelPostsDto(
    val posts: List<ChannelPostDto> = emptyList(),
    @SerialName("has_more") val hasMore: Boolean = false,
)

/** Тело `POST /v1/channels/{id}/posts`. */
@Serializable
internal data class ChannelPostCreateDto(
    @SerialName("client_id") val clientId: String,
    val ep: Int,
    val body: String,
    @SerialName("parent_id") val parentId: String? = null,
    @SerialName("attachment_ids") val attachmentIds: List<String>? = null,
)

/** Тело `PATCH /v1/channels/{id}/posts/{post_id}`. */
@Serializable
internal data class ChannelPostEditDto(val ep: Int, val body: String)

/** Тело `POST …/pin`. */
@Serializable
internal data class ChannelPinDto(val pinned: Boolean)

/** Тело `POST /v1/channels/{id}/read`. */
@Serializable
internal data class ChannelReadDto(val num: Long)

/** Тело и ответ `POST /v1/channels/{id}/epoch`. */
@Serializable
internal data class ChannelEpochDto(val ep: Int)

/** Ответ `GET /v1/channels/{id}/key-requests`. */
@Serializable
internal data class ChannelKeyRequestsDto(val requests: List<ChannelKeyRequestDto> = emptyList())

/** Запрос ключа: кому не хватает. */
@Serializable
internal data class ChannelKeyRequestDto(
    @SerialName("member_id") val memberId: String,
    @SerialName("created_at") val createdAt: Long = 0,
)

/** Тело `DELETE /v1/channels/{id}/key-requests`. */
@Serializable
internal data class ChannelKeyRequestsClearDto(@SerialName("member_ids") val memberIds: List<String>)

/** Ключ одной эпохи: в `ks` сервисного `channel_key` и в кадре `channel_keys` пакета истории. */
@Serializable
internal data class ChannelEpochKeyDto(val ep: Int, val k: String)

/**
 * Открытый текст поста (как содержимое группы, `e2e.md`): текст, вложение, стикер, превью, имя автора, ответ.
 *
 * @property r ответ: `num` поста/комментария.
 */
@Serializable
internal data class ChannelContentDto(
    val v: Int = 1,
    val text: String? = null,
    val attachment: AttachmentKey? = null,
    val st: StickerDto? = null,
    val lp: LinkPreviewDto? = null,
    val n: String? = null,
    val r: Long? = null,
)
