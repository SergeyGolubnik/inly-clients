/*
 * HttpCommunicationBackend.kt
 * Inly Android · Services · Общение · Сервер
 *
 * Что делает: отправляет запросы приглашений, ссылок, контактов и блоков через клиент сервера: тело — JSON по DTO,
 * токен и повтор после 401 — у HttpBackendClient.
 * Зачем: HttpBackendClient не растёт сверх лимита класса, а маршруты блока D лежат вместе.
 * Связи: реализует CommunicationBackend; пользуется AuthorizedGateway и DTO backend/dto.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.models.communication.ActiveInvite
import chat.inly.messenger.models.communication.BlockRecord
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.communication.InviteTicket
import chat.inly.messenger.models.communication.LinkInfo
import chat.inly.messenger.models.communication.RedeemResult
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.BlocksResponse
import chat.inly.messenger.services.backend.dto.ContactBlockResponse
import chat.inly.messenger.services.backend.dto.ContactPatchRequest
import chat.inly.messenger.services.backend.dto.ContactsResponse
import chat.inly.messenger.services.backend.dto.InviteListResponse
import chat.inly.messenger.services.backend.dto.InviteRequest
import chat.inly.messenger.services.backend.dto.InviteResponse
import chat.inly.messenger.services.backend.dto.LinkDto
import chat.inly.messenger.services.backend.dto.RedeemResponse
import chat.inly.messenger.services.backend.dto.RevokeResponse
import chat.inly.messenger.services.backend.dto.UnblockResponse
import chat.inly.messenger.services.backend.map

/**
 * Маршруты «Общения» поверх клиента сервера.
 *
 * @property gateway запросы с токеном устройства: HttpBackendClient.gateway.
 */
@Suppress("TooManyFunctions") // реализует весь CommunicationBackend
internal class HttpCommunicationBackend(private val gateway: AuthorizedGateway) : CommunicationBackend {
    /** Новый код контакта; пустое имя не отправляется. */
    override suspend fun createInvite(language: String, label: String?): BackendResult<InviteTicket> {
        // Тело запроса: вид, свой язык и имя пригласившего.
        val body = BackendJson.format.encodeToString(
            InviteRequest.serializer(),
            InviteRequest(language = language, label = label?.takeIf(String::isNotBlank)),
        )
        return gateway.call(POST, BackendEndpoint.INVITES, body, InviteResponse.serializer())
            .map(InviteResponse::toTicket)
    }

    /** Действующие приглашения устройства; пустой ответ — пустой список. */
    override suspend fun listInvites(): BackendResult<List<ActiveInvite>> =
        gateway.call(GET, BackendEndpoint.INVITES, null, InviteListResponse.serializer())
            .map { response -> response.invites.map { it.toInvite() } }

    /** Отзыв кода; сервер отвечает `revoked`. */
    override suspend fun revokeInvite(code: String): BackendResult<Unit> =
        gateway.call(DELETE, "${BackendEndpoint.INVITES}/$code", null, RevokeResponse.serializer()).map { }

    /** Погашение чужого кода. */
    override suspend fun redeem(code: String): BackendResult<RedeemResult> =
        gateway.call(POST, "${BackendEndpoint.INVITES}/$code/redeem", "{}", RedeemResponse.serializer())
            .map(RedeemResponse::toResult)

    /** Состояние ссылки; вид, которого приложение не знает, — `Malformed`. */
    override suspend fun link(code: String): BackendResult<LinkInfo> =
        when (val reply = gateway.call(GET, "${BackendEndpoint.LINKS}/$code", null, LinkDto.serializer())) {
            is BackendResult.Failure -> reply
            is BackendResult.Success -> reply.value.toInfo(code)?.let { BackendResult.Success(it) }
                ?: BackendResult.Failure(BackendError.Malformed)
        }

    /** Контакты устройства. */
    override suspend fun contacts(): BackendResult<List<Contact>> =
        gateway.call(GET, BackendEndpoint.CONTACTS, null, ContactsResponse.serializer())
            .map { response -> response.contacts.map { it.toContact() } }

    /** Меняет присланные поля контакта; ответ сервера не нужен. */
    override suspend fun updateContact(id: String, muted: Boolean?): BackendResult<Unit> {
        // Тело запроса: только меняемые поля.
        val body = BackendJson.format.encodeToString(
            ContactPatchRequest.serializer(),
            ContactPatchRequest(muted = muted),
        )
        return gateway.send(PATCH, "${BackendEndpoint.CONTACTS}/$id", body, binary = false).map { }
    }

    /** Удаляет строку контакта. */
    override suspend fun deleteContact(id: String): BackendResult<Unit> =
        gateway.send(DELETE, "${BackendEndpoint.CONTACTS}/$id", null, binary = false).map { }

    /** Блок или разблок контакта: `POST` ставит, `DELETE` снимает. */
    override suspend fun setBlocked(id: String, blocked: Boolean): BackendResult<Unit> =
        gateway.call(
            method = if (blocked) POST else DELETE,
            path = "${BackendEndpoint.CONTACTS}/$id/block",
            body = if (blocked) "{}" else null,
            strategy = ContactBlockResponse.serializer(),
        ).map { }

    /** Блоки устройства; запись неизвестного вида пропускается. */
    override suspend fun blocks(): BackendResult<List<BlockRecord>> =
        gateway.call(GET, BackendEndpoint.BLOCKS, null, BlocksResponse.serializer())
            .map { response -> response.blocks.mapNotNull { it.toRecord() } }

    /** Снимает блок. */
    override suspend fun unblock(blockId: String): BackendResult<Unit> =
        gateway.call(DELETE, "${BackendEndpoint.BLOCKS}/$blockId", null, UnblockResponse.serializer()).map { }

    /** Методы запросов «Общения». */
    private companion object {
        /** Чтение. */
        const val GET = "GET"

        /** Создание и действия. */
        const val POST = "POST"

        /** Частичное изменение (контакт). */
        const val PATCH = "PATCH"

        /** Удаление. */
        const val DELETE = "DELETE"
    }
}
