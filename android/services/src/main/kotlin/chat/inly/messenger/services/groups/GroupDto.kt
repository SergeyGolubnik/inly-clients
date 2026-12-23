/*
 * GroupDto.kt
 * Inly Android · Services · Группы · DTO
 *
 * Что делает: тела и ответы `/v1/groups*` байт в байт как в protocol/openapi.yaml (tag groups) и groups.md.
 * Зачем: разбор отдельно от каталога групп; форму сверяет тест по ответам сервера.
 * Связи: собирает и разбирает HttpGroupsBackend; в модели превращают `toGroup()` и `toMember()`.
 */

package chat.inly.messenger.services.groups

import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.backend.dto.EnvelopeInDto
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Группа (`Group`). */
@Serializable
internal data class GroupDto(
    val id: String,
    val title: String,
    @SerialName("photo_version") val photoVersion: Int? = null,
    @SerialName("my_role") val myRole: String = "member",
    @SerialName("my_member_id") val myMemberId: String,
    @SerialName("join_approval") val joinApproval: Boolean = true,
    val muted: Boolean = false,
    @SerialName("member_count") val memberCount: Int = 0,
    @SerialName("created_at") val createdAt: Long = 0,
    @SerialName("invite_url") val inviteUrl: String? = null,
    @SerialName("disappear_s") val disappearS: Int = 0,
    @SerialName("disappear_by") val disappearBy: String? = null,
    val kind: String? = null,
    val comments: Boolean = false,
    @SerialName("subscriber_count") val subscriberCount: Int = 0,
    @SerialName("channel_ep") val channelEp: Int = 0,
    @SerialName("channel_rekey") val channelRekey: Boolean = false,
) {
    /** Модель. */
    fun toGroup(): Group = Group(
        id = id.lowercase(), title = title, photoVersion = photoVersion, myRole = GroupRole.fromWire(myRole),
        myMemberId = myMemberId.lowercase(), joinApproval = joinApproval, muted = muted, memberCount = memberCount,
        createdAt = createdAt, inviteUrl = inviteUrl, disappearS = disappearS.coerceAtLeast(0),
        disappearBy = disappearBy?.lowercase(), kind = GroupKind.fromWire(kind), comments = comments,
        subscriberCount = subscriberCount, channelEp = channelEp.coerceAtLeast(0), channelRekey = channelRekey,
    )
}

/** Участник (`GroupMember`). */
@Serializable
internal data class GroupMemberDto(
    @SerialName("member_id") val memberId: String,
    val role: String = "member",
    @SerialName("contact_id") val contactId: String? = null,
    val me: Boolean = false,
    @SerialName("avatar_version") val avatarVersion: Int? = null,
    val devices: List<Int> = emptyList(),
    @SerialName("joined_at") val joinedAt: Long = 0,
) {
    /** Модель. */
    fun toMember(): GroupMember = GroupMember(
        memberId = memberId.lowercase(),
        role = GroupRole.fromWire(role),
        contactId = contactId?.lowercase(),
        me = me,
        avatarVersion = avatarVersion,
        devices = devices,
        joinedAt = joinedAt,
    )
}

/** Ответ `GET /v1/groups`. */
@Serializable
internal data class GroupListDto(val groups: List<GroupDto> = emptyList())

/** Ответ `GET /v1/groups/{id}`. */
@Serializable
internal data class GroupViewDto(val group: GroupDto, val members: List<GroupMemberDto> = emptyList())

/** Ответ с одной группой. */
@Serializable
internal data class GroupResponseDto(val group: GroupDto)

/** Тело `POST /v1/groups`. */
@Serializable
internal data class GroupCreateDto(
    @SerialName("client_id") val clientId: String,
    val title: String,
    @SerialName("member_contact_ids") val memberContactIds: List<String>,
    val kind: String? = null,
)

/** Тело `PATCH /v1/groups/{id}`. */
@Serializable
internal data class GroupPatchDto(
    val title: String? = null,
    @SerialName("join_approval") val joinApproval: Boolean? = null,
    val muted: Boolean? = null,
    @SerialName("disappear_s") val disappearS: Int? = null,
    val comments: Boolean? = null,
)

/** Тело `PUT /v1/groups/{id}/photo`. */
@Serializable
internal data class GroupPhotoDto(val image: String)

/** Тело `POST /v1/groups/{id}/members`. */
@Serializable
internal data class GroupAddMembersDto(@SerialName("contact_ids") val contactIds: List<String>)

/** Тело `PATCH /v1/groups/{id}/members/{member_id}`. */
@Serializable
internal data class GroupRoleDto(val role: String)

/** Ответ `POST /v1/groups/{id}/invite`. */
@Serializable
internal data class GroupInviteDto(val code: String, val url: String)

/** Ответ `GET /v1/groups/join/{code}`. */
@Serializable
internal data class GroupJoinPreviewDto(
    @SerialName("group_id") val groupId: String,
    val title: String,
    val kind: String? = null,
    @SerialName("photo_version") val photoVersion: Int? = null,
    @SerialName("member_count") val memberCount: Int = 0,
    @SerialName("join_approval") val joinApproval: Boolean = true,
    val member: Boolean = false,
) {
    /** Модель превью: `kind` нет — группа (C-0073). */
    fun toPreview(): GroupInvitePreview = GroupInvitePreview(
        groupId = groupId.lowercase(),
        title = title,
        memberCount = memberCount,
        joinApproval = joinApproval,
        member = member,
        kind = GroupKind.fromWire(kind),
    )
}

/** Ответ `POST /v1/groups/join/{code}`: группа или заявка. */
@Serializable
internal data class GroupJoinDto(
    val group: GroupDto? = null,
    val pending: Boolean = false,
    @SerialName("group_id") val groupId: String? = null,
)

/** Заявка на вступление. */
@Serializable
internal data class GroupRequestDto(
    val id: String,
    @SerialName("contact_id") val contactId: String? = null,
    @SerialName("avatar_version") val avatarVersion: Int? = null,
    @SerialName("created_at") val createdAt: Long = 0,
)

/** Ответ `GET /v1/groups/{id}/requests`. */
@Serializable
internal data class GroupRequestListDto(val requests: List<GroupRequestDto> = emptyList())

/** Тело `POST /v1/groups/{id}/requests/{rid}`. */
@Serializable
internal data class GroupDecisionDto(val approve: Boolean)

/** Тело `POST /v1/groups/{id}/reports`. */
@Serializable
internal data class GroupReportRequestDto(
    @SerialName("message_id") val messageId: String,
    val reason: String,
    val envelopes: List<EnvelopeOutDto>,
)

/** Жалоба для админа. */
@Serializable
internal data class GroupReportDto(
    val id: String,
    @SerialName("message_id") val messageId: String,
    @SerialName("sender_member_id") val senderMemberId: String? = null,
    @SerialName("reporter_member_id") val reporterMemberId: String,
    val reason: String,
    @SerialName("created_at") val createdAt: Long = 0,
    val envelope: EnvelopeInDto? = null,
)

/** Ответ `GET /v1/groups/{id}/reports`. */
@Serializable
internal data class GroupReportListDto(val reports: List<GroupReportDto> = emptyList())

/** Тело `POST /v1/groups/{id}/reports/{rid}`. */
@Serializable
internal data class GroupResolveDto(val action: String)
