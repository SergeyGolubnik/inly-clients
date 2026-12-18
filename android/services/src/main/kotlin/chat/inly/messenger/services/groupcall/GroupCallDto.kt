/*
 * GroupCallDto.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: тела запросов и ответов групповых звонков (protocol/group-calls.md, openapi `GroupCall*`).
 * Зачем: сервер ведёт звонок и выдаёт токен комнаты LiveKit; медиа и ключи кадров — мимо него (ADR-078).
 * Связи: HttpGroupCallsBackend; модели — GroupCallInfo, GroupCallJoin.
 */

package chat.inly.messenger.services.groupcall

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `GroupCall`.
 * @property identities полные identity в порядке списка participants.
 */
@Serializable
internal data class GroupCallDto(
    val id: String,
    @SerialName("group_id") val groupId: String,
    val kind: String,
    @SerialName("started_by") val startedBy: String,
    @SerialName("started_at") val startedAt: Long,
    @SerialName("ended_at") val endedAt: Long? = null,
    val participants: List<String>,
    val identities: List<String>,
    @SerialName("max_participants") val maxParticipants: Int = GroupCallInfo.MAX,
) {
    fun model(): GroupCallInfo = GroupCallInfo(
        id = id.lowercase(),
        groupId = groupId.lowercase(),
        video = kind == KIND_VIDEO,
        startedBy = startedBy.lowercase(),
        startedAt = startedAt,
        ended = endedAt != null,
        participants = participants.map { it.lowercase() },
        identities = identities.map { it.lowercase() },
        maxParticipants = maxParticipants,
    )

    companion object {
        const val KIND_VIDEO = "video"
        const val KIND_AUDIO = "audio"
    }
}

/** ICE-сервер (`IceServer`). */
@Serializable
internal data class GroupIceServerDto(
    val urls: List<String>,
    val username: String? = null,
    val credential: String? = null,
)

/** `GroupCallJoin`. */
@Serializable
internal data class GroupCallJoinDto(
    val call: GroupCallDto,
    @SerialName("lk_url") val lkUrl: String,
    val token: String,
    val identity: String,
    @SerialName("ice_servers") val iceServers: List<GroupIceServerDto> = emptyList(),
    @SerialName("ttl_s") val ttlS: Long = 0,
) {
    fun model(): GroupCallJoin = GroupCallJoin(
        call = call.model(),
        url = lkUrl,
        token = token,
        identity = identity.lowercase(),
        iceServers = iceServers.map { GroupCallJoin.Ice(it.urls, it.username, it.credential) },
    )
}

/** `GroupCallActive`. */
@Serializable
internal data class GroupCallActiveDto(val call: GroupCallDto? = null)

/** `GroupCallCreateRequest`. */
@Serializable
internal data class GroupCallCreateDto(@SerialName("client_id") val clientId: String, val kind: String)

/** `GroupCallOk`. */
@Serializable
internal data class GroupCallOkDto(val ok: Boolean = true)
