/*
 * ChannelsBackend.kt
 * Inly Android · Services · Каналы
 *
 * Что делает: маршруты `/v1/channels/{id}/…` (protocol/channels.md): лента постов по `seq`, пост, правка, удаление,
 * реакция, закреп, прочитано, смена эпохи, запросы ключа.
 * Зачем: сервер хранит пост одной строкой (ADR-080) — отдельно от `/v1/messages`.
 * Связи: ChannelService; HTTP — AuthorizedGateway.
 */

package chat.inly.messenger.services.channels

import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.map
import chat.inly.messenger.services.communication.call
import kotlinx.serialization.KSerializer

/** Сервер каналов. */
@Suppress("TooManyFunctions") // по функции на маршрут channels.md
internal interface ChannelsBackend {
    /** `GET posts?after=&limit=` — новые и изменённые по возрастанию `seq`. */
    suspend fun posts(groupId: String, after: Long, limit: Int): BackendResult<ChannelPostsDto>

    /** `POST posts` — пост или комментарий; повтор `client_id` — тот же пост. */
    suspend fun create(groupId: String, body: ChannelPostCreateDto): BackendResult<ChannelPostDto>

    /** `PATCH posts/{post_id}` — правка своего. */
    suspend fun edit(groupId: String, postId: String, body: ChannelPostEditDto): BackendResult<ChannelPostDto>

    /** `DELETE posts/{post_id}`. */
    suspend fun delete(groupId: String, postId: String): BackendResult<ChannelPostDto>

    /** `POST posts/{post_id}/reaction {emoji|null}`. */
    suspend fun react(groupId: String, postId: String, emoji: String?): BackendResult<ChannelPostDto>

    /** `POST posts/{post_id}/pin {pinned}`. */
    suspend fun pin(groupId: String, postId: String, pinned: Boolean): BackendResult<ChannelPostDto>

    /** `POST read {num}`. */
    suspend fun read(groupId: String, num: Long): BackendResult<Unit>

    /** `POST epoch {ep}` → новая эпоха; `409 channel_epoch_stale` — другой автор успел. */
    suspend fun epoch(groupId: String, ep: Int): BackendResult<Int>

    /** `POST key-requests` — моему устройству не хватает ключа. */
    suspend fun requestKey(groupId: String): BackendResult<Unit>

    /** `GET key-requests` (авторы) — `member_id` тех, кому нужен ключ. */
    suspend fun keyRequests(groupId: String): BackendResult<List<String>>

    /** `DELETE key-requests {member_ids}` — ключи разосланы. */
    suspend fun clearKeyRequests(groupId: String, memberIds: List<String>): BackendResult<Unit>
}

/** [ChannelsBackend] по HTTP. */
@Suppress("TooManyFunctions") // по функции на маршрут channels.md
internal class HttpChannelsBackend(private val gateway: AuthorizedGateway) : ChannelsBackend {
    override suspend fun posts(groupId: String, after: Long, limit: Int): BackendResult<ChannelPostsDto> =
        gateway.call(GET, "${base(groupId)}/posts?after=$after&limit=$limit", null, ChannelPostsDto.serializer())

    override suspend fun create(groupId: String, body: ChannelPostCreateDto): BackendResult<ChannelPostDto> =
        gateway.call(POST, "${base(groupId)}/posts", encode(ChannelPostCreateDto.serializer(), body), POST_DTO)

    override suspend fun edit(groupId: String, postId: String, body: ChannelPostEditDto) =
        gateway.call(PATCH, post(groupId, postId), encode(ChannelPostEditDto.serializer(), body), POST_DTO)

    override suspend fun delete(groupId: String, postId: String): BackendResult<ChannelPostDto> =
        gateway.call(DELETE, post(groupId, postId), null, POST_DTO)

    override suspend fun react(groupId: String, postId: String, emoji: String?): BackendResult<ChannelPostDto> {
        // `null` пишется явно: без поля сервер ответит 400 (формат запросов опускает null).
        val body = if (emoji == null) {
            """{"emoji":null}"""
        } else {
            """{"emoji":${BackendJson.format.encodeToString(emoji)}}"""
        }
        return gateway.call(POST, "${post(groupId, postId)}/reaction", body, POST_DTO)
    }

    override suspend fun pin(groupId: String, postId: String, pinned: Boolean): BackendResult<ChannelPostDto> =
        gateway.call(
            POST,
            "${post(groupId, postId)}/pin",
            encode(ChannelPinDto.serializer(), ChannelPinDto(pinned)),
            POST_DTO,
        )

    override suspend fun read(groupId: String, num: Long): BackendResult<Unit> =
        gateway.send(
            POST,
            "${base(groupId)}/read",
            encode(ChannelReadDto.serializer(), ChannelReadDto(num)),
            binary = false,
        )
            .map { }

    override suspend fun epoch(groupId: String, ep: Int): BackendResult<Int> =
        gateway.call(
            POST,
            "${base(groupId)}/epoch",
            encode(ChannelEpochDto.serializer(), ChannelEpochDto(ep)),
            ChannelEpochDto.serializer(),
        )
            .map { it.ep }

    override suspend fun requestKey(groupId: String): BackendResult<Unit> =
        gateway.send(POST, "${base(groupId)}/key-requests", null, binary = false).map { }

    override suspend fun keyRequests(groupId: String): BackendResult<List<String>> =
        gateway.call(GET, "${base(groupId)}/key-requests", null, ChannelKeyRequestsDto.serializer())
            .map { reply -> reply.requests.map { it.memberId.lowercase() } }

    override suspend fun clearKeyRequests(groupId: String, memberIds: List<String>): BackendResult<Unit> {
        val body = encode(ChannelKeyRequestsClearDto.serializer(), ChannelKeyRequestsClearDto(memberIds))
        return gateway.send(DELETE, "${base(groupId)}/key-requests", body, binary = false).map { }
    }

    private fun base(groupId: String) = "$CHANNELS/$groupId"

    private fun post(groupId: String, postId: String) = "${base(groupId)}/posts/$postId"

    private fun <T> encode(serializer: KSerializer<T>, value: T): String =
        BackendJson.format.encodeToString(serializer, value)

    private companion object {
        const val CHANNELS = "v1/channels"
        const val GET = "GET"
        const val POST = "POST"
        const val PATCH = "PATCH"
        const val DELETE = "DELETE"
        val POST_DTO = ChannelPostDto.serializer()
    }
}
