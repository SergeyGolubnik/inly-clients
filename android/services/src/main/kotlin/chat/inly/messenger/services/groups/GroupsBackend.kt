/*
 * GroupsBackend.kt
 * Inly Android · Services · Группы · Сервер
 *
 * Что делает: маршруты `/v1/groups*` (C-0051, protocol/groups.md): список и группа с участниками, создание, название и
 * «без звука», состав и роли, фото, ссылка и заявки, жалобы. Сообщения группы — через MessagesBackend
 * с ключом `g:<id>`.
 * Зачем: GroupDirectory и экраны работают с интерфейсом, тесты — с фейком.
 * Связи: HTTP — AuthorizedGateway; DTO — GroupDto.kt; аналог на iOS — GroupsBackend.swift.
 */

package chat.inly.messenger.services.groups

import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto
import chat.inly.messenger.services.backend.map
import chat.inly.messenger.services.communication.call

/** Группы на сервере. */
@Suppress("TooManyFunctions") // по функции на маршрут protocol/groups.md
internal interface GroupsBackend {
    /** `GET /v1/groups?kinds=group,channel` — группы и каналы (C-0073). */
    suspend fun list(): BackendResult<List<GroupDto>>

    /** `POST /v1/groups {kind: "channel"}` — канал (C-0073); добавленные контакты — подписчики. */
    suspend fun createChannel(clientId: String, title: String, contactIds: List<String>): BackendResult<GroupDto> =
        BackendResult.Failure(BackendError.Network)

    /** `PATCH /v1/groups/{id} {comments}` — переключатель комментариев канала (C-0073). */
    suspend fun setComments(id: String, on: Boolean): BackendResult<GroupDto> =
        BackendResult.Failure(BackendError.Network)

    /** `GET /v1/groups/{id}` — группа и участники. */
    suspend fun get(id: String): BackendResult<GroupViewDto>

    /** `POST /v1/groups`. */
    suspend fun create(clientId: String, title: String, contactIds: List<String>): BackendResult<GroupDto>

    /** `PATCH /v1/groups/{id}`: поля `null` не меняются. */
    suspend fun update(
        id: String,
        title: String? = null,
        joinApproval: Boolean? = null,
        muted: Boolean? = null,
        disappearS: Int? = null,
    ): BackendResult<GroupDto>

    /** `DELETE /v1/groups/{id}` (владелец). */
    suspend fun delete(id: String): BackendResult<Unit>

    /** `PUT /v1/groups/{id}/photo` (JPEG) или `DELETE` при [jpeg] = `null`. */
    suspend fun setPhoto(id: String, jpeg: ByteArray?): BackendResult<Unit>

    /** `POST /v1/groups/{id}/members` — добавить моих контактов. */
    suspend fun addMembers(id: String, contactIds: List<String>): BackendResult<Unit>

    /** `DELETE /v1/groups/{id}/members/{member_id}` — удалить (свой — выйти). */
    suspend fun removeMember(id: String, memberId: String): BackendResult<Unit>

    /** `PATCH /v1/groups/{id}/members/{member_id}` — роль (`owner` — передать владение). */
    suspend fun setRole(id: String, memberId: String, role: String): BackendResult<Unit>

    /** `POST /v1/groups/{id}/invite` — новая ссылка; `DELETE` при [revoke]. */
    suspend fun invite(id: String, revoke: Boolean = false): BackendResult<GroupInviteDto?>

    /** `GET /v1/groups/join/{code}` — превью ссылки. */
    suspend fun preview(code: String): BackendResult<GroupJoinPreviewDto>

    /** `POST /v1/groups/join/{code}` — вступить; `pending` — ждём одобрения. */
    suspend fun join(code: String): BackendResult<GroupJoinDto>

    /** `GET /v1/groups/{id}/requests`. */
    suspend fun requests(id: String): BackendResult<List<GroupRequestDto>>

    /** `POST /v1/groups/{id}/requests/{rid}`. */
    suspend fun decide(id: String, requestId: String, approve: Boolean): BackendResult<Unit>

    /** `POST /v1/groups/{id}/reports` — жалоба с копией админам конвертами. */
    suspend fun report(
        id: String,
        messageId: String,
        reason: String,
        envelopes: List<EnvelopeOutDto>,
    ): BackendResult<Unit>

    /** `GET /v1/groups/{id}/reports` (admin/owner). */
    suspend fun reports(id: String): BackendResult<List<GroupReportDto>>

    /** `POST /v1/groups/{id}/reports/{rid}` — `delete` | `remove` | `dismiss`. */
    suspend fun resolve(id: String, reportId: String, action: String): BackendResult<Unit>
}

/** HTTP-реализация через шлюз с токеном устройства. */
@Suppress("TooManyFunctions")
internal class HttpGroupsBackend(private val gateway: AuthorizedGateway) : GroupsBackend {
    override suspend fun list(): BackendResult<List<GroupDto>> =
        gateway.call(GET, "$GROUPS?kinds=group,channel", null, GroupListDto.serializer()).map { it.groups }

    override suspend fun createChannel(
        clientId: String,
        title: String,
        contactIds: List<String>,
    ): BackendResult<GroupDto> {
        val body = encode(GroupCreateDto.serializer(), GroupCreateDto(clientId, title, contactIds, kind = "channel"))
        return gateway.call(POST, GROUPS, body, GroupResponseDto.serializer()).map { it.group }
    }

    override suspend fun setComments(id: String, on: Boolean): BackendResult<GroupDto> {
        val body = encode(GroupPatchDto.serializer(), GroupPatchDto(comments = on))
        return gateway.call(PATCH, "$GROUPS/$id", body, GroupResponseDto.serializer()).map { it.group }
    }

    override suspend fun get(id: String): BackendResult<GroupViewDto> =
        gateway.call(GET, "$GROUPS/$id", null, GroupViewDto.serializer())

    override suspend fun create(clientId: String, title: String, contactIds: List<String>): BackendResult<GroupDto> {
        val body = encode(GroupCreateDto.serializer(), GroupCreateDto(clientId, title, contactIds))
        return gateway.call(POST, GROUPS, body, GroupResponseDto.serializer()).map { it.group }
    }

    override suspend fun update(
        id: String,
        title: String?,
        joinApproval: Boolean?,
        muted: Boolean?,
        disappearS: Int?,
    ): BackendResult<GroupDto> {
        val body = encode(GroupPatchDto.serializer(), GroupPatchDto(title, joinApproval, muted, disappearS))
        return gateway.call(PATCH, "$GROUPS/$id", body, GroupResponseDto.serializer()).map { it.group }
    }

    override suspend fun delete(id: String): BackendResult<Unit> =
        gateway.send(DELETE, "$GROUPS/$id", null, binary = false).map { }

    override suspend fun setPhoto(id: String, jpeg: ByteArray?): BackendResult<Unit> {
        if (jpeg == null) return gateway.send(DELETE, "$GROUPS/$id/photo", null, binary = false).map { }
        val body = encode(GroupPhotoDto.serializer(), GroupPhotoDto(java.util.Base64.getEncoder().encodeToString(jpeg)))
        return gateway.send(PUT, "$GROUPS/$id/photo", body, binary = false).map { }
    }

    override suspend fun addMembers(id: String, contactIds: List<String>): BackendResult<Unit> {
        val body = encode(GroupAddMembersDto.serializer(), GroupAddMembersDto(contactIds))
        return gateway.send(POST, "$GROUPS/$id/members", body, binary = false).map { }
    }

    override suspend fun removeMember(id: String, memberId: String): BackendResult<Unit> =
        gateway.send(DELETE, "$GROUPS/$id/members/$memberId", null, binary = false).map { }

    override suspend fun setRole(id: String, memberId: String, role: String): BackendResult<Unit> {
        val body = encode(GroupRoleDto.serializer(), GroupRoleDto(role))
        return gateway.send(PATCH, "$GROUPS/$id/members/$memberId", body, binary = false).map { }
    }

    override suspend fun invite(id: String, revoke: Boolean): BackendResult<GroupInviteDto?> =
        if (revoke) {
            gateway.send(DELETE, "$GROUPS/$id/invite", null, binary = false).map { null }
        } else {
            gateway.call(POST, "$GROUPS/$id/invite", "{}", GroupInviteDto.serializer())
        }

    override suspend fun preview(code: String): BackendResult<GroupJoinPreviewDto> =
        gateway.call(GET, "$GROUPS/join/$code", null, GroupJoinPreviewDto.serializer())

    override suspend fun join(code: String): BackendResult<GroupJoinDto> =
        gateway.call(POST, "$GROUPS/join/$code", "{}", GroupJoinDto.serializer())

    override suspend fun requests(id: String): BackendResult<List<GroupRequestDto>> =
        gateway.call(GET, "$GROUPS/$id/requests", null, GroupRequestListDto.serializer()).map { it.requests }

    override suspend fun decide(id: String, requestId: String, approve: Boolean): BackendResult<Unit> {
        val body = encode(GroupDecisionDto.serializer(), GroupDecisionDto(approve))
        return gateway.send(POST, "$GROUPS/$id/requests/$requestId", body, binary = false).map { }
    }

    override suspend fun report(
        id: String,
        messageId: String,
        reason: String,
        envelopes: List<EnvelopeOutDto>,
    ): BackendResult<Unit> {
        val body = encode(GroupReportRequestDto.serializer(), GroupReportRequestDto(messageId, reason, envelopes))
        return gateway.send(POST, "$GROUPS/$id/reports", body, binary = false).map { }
    }

    override suspend fun reports(id: String): BackendResult<List<GroupReportDto>> =
        gateway.call(GET, "$GROUPS/$id/reports", null, GroupReportListDto.serializer()).map { it.reports }

    override suspend fun resolve(id: String, reportId: String, action: String): BackendResult<Unit> {
        val body = encode(GroupResolveDto.serializer(), GroupResolveDto(action))
        return gateway.send(POST, "$GROUPS/$id/reports/$reportId", body, binary = false).map { }
    }

    private fun <T> encode(serializer: kotlinx.serialization.KSerializer<T>, value: T): String =
        BackendJson.format.encodeToString(serializer, value)

    /** Значения запросов. */
    private companion object {
        const val GROUPS = "v1/groups"
        const val GET = "GET"
        const val POST = "POST"
        const val PUT = "PUT"
        const val PATCH = "PATCH"
        const val DELETE = "DELETE"
    }
}
