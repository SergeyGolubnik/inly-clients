/*
 * GroupCallsBackend.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: маршруты групповых звонков (protocol/group-calls.md): старт/вход, идущий звонок, вход по пушу,
 * отказ, выход.
 * Зачем: сервер ведёт звонок и выдаёт токен комнаты; сам звонок — LiveKit (GroupCallManager).
 * Связи: AuthorizedGateway; DTO — GroupCallDto.kt.
 */

package chat.inly.messenger.services.groupcall

import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.map
import chat.inly.messenger.services.communication.call

/** Групповые звонки на сервере. */
internal interface GroupCallsBackend {
    /** `POST /v1/groups/{id}/calls` — начать или войти в идущий. */
    suspend fun start(groupId: String, clientId: String, video: Boolean): BackendResult<GroupCallJoin>

    /** `POST /v1/group-calls/{id}/join`. */
    suspend fun join(callId: String): BackendResult<GroupCallJoin>

    /** `POST /v1/group-calls/{id}/decline`. */
    suspend fun decline(callId: String): BackendResult<Unit>

    /** `POST /v1/group-calls/{id}/leave`. */
    suspend fun leave(callId: String): BackendResult<Unit>

    /** `GET /v1/groups/{id}/calls/active`. */
    suspend fun active(groupId: String): BackendResult<GroupCallInfo?>
}

/** Групповые звонки по HTTP. */
internal class HttpGroupCallsBackend(private val gateway: AuthorizedGateway) : GroupCallsBackend {
    override suspend fun start(groupId: String, clientId: String, video: Boolean): BackendResult<GroupCallJoin> {
        val kind = if (video) GroupCallDto.KIND_VIDEO else GroupCallDto.KIND_AUDIO
        val body = BackendJson.format.encodeToString(
            GroupCallCreateDto.serializer(),
            GroupCallCreateDto(clientId, kind),
        )
        return gateway.call(POST, "$GROUPS/$groupId/calls", body, GroupCallJoinDto.serializer()).map { it.model() }
    }

    override suspend fun join(callId: String): BackendResult<GroupCallJoin> =
        gateway.call(POST, "$CALLS/$callId/join", EMPTY, GroupCallJoinDto.serializer()).map { it.model() }

    override suspend fun decline(callId: String): BackendResult<Unit> =
        gateway.call(POST, "$CALLS/$callId/decline", EMPTY, GroupCallOkDto.serializer()).map { }

    override suspend fun leave(callId: String): BackendResult<Unit> =
        gateway.call(POST, "$CALLS/$callId/leave", EMPTY, GroupCallOkDto.serializer()).map { }

    override suspend fun active(groupId: String): BackendResult<GroupCallInfo?> {
        // Для бывшего участника доступной комнаты нет. При сбое сети оставляем последнее состояние.
        val result = gateway.call(GET, "$GROUPS/$groupId/calls/active", null, GroupCallActiveDto.serializer())
        val code = ((result as? BackendResult.Failure)?.error as? BackendError.Http)?.code
        return when (code) {
            BackendErrorCode.GROUP_NOT_FOUND, BackendErrorCode.GROUP_FORBIDDEN -> BackendResult.Success(null)
            else -> result.map { it.call?.model() }
        }
    }

    private companion object {
        const val GROUPS = "v1/groups"
        const val CALLS = "v1/group-calls"
        const val GET = "GET"
        const val POST = "POST"
        const val EMPTY = "{}"
    }
}
