/*
 * HttpMessagesBackend.kt
 * Inly Android · Services · Сообщения · Сервер
 *
 * Что делает: отправляет запросы сообщений через клиент сервера: тело — JSON по DTO, токен и повтор после 401 — у
 * HttpBackendClient.
 * Зачем: HttpBackendClient не растёт сверх лимита класса, а маршруты блока H лежат вместе.
 * Связи: реализует MessagesBackend; пользуется AuthorizedGateway и DTO backend/dto.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.core.util.WallClock
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.AckRequestDto
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.EditRequestDto
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto
import chat.inly.messenger.services.backend.dto.FeedResponseDto
import chat.inly.messenger.services.backend.dto.PinRequestDto
import chat.inly.messenger.services.backend.dto.ResealRequestDto
import chat.inly.messenger.services.backend.dto.RetriesResponseDto
import chat.inly.messenger.services.backend.dto.RetryQueuedDto
import chat.inly.messenger.services.backend.dto.RetryRequestDto
import chat.inly.messenger.services.backend.dto.RetryTargetDto
import chat.inly.messenger.services.backend.dto.SendRequestDto
import chat.inly.messenger.services.backend.dto.SendResponseDto
import chat.inly.messenger.services.backend.map
import chat.inly.messenger.services.communication.call
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Маршруты сообщений поверх клиента сервера.
 *
 * @property gateway запросы с токеном устройства: HttpBackendClient.gateway.
 * @property wallClock часы: время записи ленты, если сервер не прислал `created_at`.
 */
@Suppress("TooManyFunctions") // по функции на маршрут сообщений protocol/openapi.yaml
internal class HttpMessagesBackend(
    private val gateway: AuthorizedGateway,
    private val wallClock: WallClock,
) : MessagesBackend {
    /** Порция ленты. */
    override suspend fun feed(since: Long, limit: Int): BackendResult<MessageFeedPage> {
        // Время для записей без `created_at`.
        val now = wallClock.nowEpochSeconds()
        val path = "${BackendEndpoint.MESSAGES}?since=$since&limit=$limit"
        return gateway.call(GET, path, null, FeedResponseDto.serializer())
            .map { page -> MessageFeedPage(page.messages.map { it.toItem(now) }, page.next, page.more) }
    }

    /** Отправка; пустое вложение без текста тоже допустимо — текст уходит пустой строкой. */
    override suspend fun send(message: OutgoingMessage): BackendResult<SentMessage> {
        // Даже без обёртки E2EE быстрый текст и геопозиция не должны попасть в HTTP.
        if (message.sealedOnly && message.envelopes.isNullOrEmpty()) {
            return BackendResult.Failure(BackendError.Malformed)
        }
        // Тело запроса по контракту.
        val body = BackendJson.format.encodeToString(
            SendRequestDto.serializer(),
            SendRequestDto(
                clientId = message.clientId,
                // Группа (C-0051): ключ чата `g:<id>` уходит как group_id, contact_id нет.
                contactId = message.contactId.takeUnless { GroupChat.isGroup(it) },
                groupId = GroupChat.groupId(message.contactId),
                text = if (message.envelopes != null) null else message.text,
                lang = message.language,
                replyTo = message.replyTo,
                forwarded = message.forwarded,
                attachmentId = message.attachmentId,
                envelopes = message.envelopes,
                mentions = message.mentionIds.takeIf { it.isNotEmpty() && GroupChat.isGroup(message.contactId) },
                deliverAt = message.deliverAt,
                silent = true.takeIf { message.silent },
                only = message.only,
                sos = message.sos?.kind?.wire,
            ),
        )
        return gateway.call(POST, BackendEndpoint.MESSAGES, body, SendResponseDto.serializer()).map { it.toSent() }
    }

    /** Квитанция. */
    override suspend fun acknowledge(ids: List<String>, read: Boolean, cursor: Long?): BackendResult<Unit> {
        // Тело квитанции.
        val body = BackendJson.format.encodeToString(AckRequestDto.serializer(), AckRequestDto(ids, read, cursor))
        return gateway.send(POST, BackendEndpoint.MESSAGES_ACK, body, binary = false).map { }
    }

    /** Правка текста. */
    override suspend fun edit(
        id: String,
        text: String,
        contactId: String,
        mentions: List<ChatMention>,
        linkPreview: LinkPreview?,
        requireSealed: Boolean,
    ): BackendResult<Unit> {
        if (requireSealed) return BackendResult.Failure(BackendError.Malformed)
        // Тело правки.
        val body = BackendJson.format.encodeToString(EditRequestDto.serializer(), EditRequestDto(text))
        return gateway.send(PATCH, "${BackendEndpoint.MESSAGES}/$id", body, binary = false).map { }
    }

    /** Правка конвертами (C-0049). */
    override suspend fun editSealed(id: String, envelopes: List<EnvelopeOutDto>): BackendResult<Unit> {
        // Тело правки без текста.
        val body = BackendJson.format.encodeToString(EditRequestDto.serializer(), EditRequestDto(envelopes = envelopes))
        return gateway.send(PATCH, "${BackendEndpoint.MESSAGES}/$id", body, binary = false).map { }
    }

    /** Перенос отложенного (C-0069); `null` — отправить сейчас: поле уходит явным `null`. */
    override suspend fun schedule(id: String, deliverAt: Long?): BackendResult<SentMessage> {
        // Тело с явным `null` для «сейчас».
        val body = buildJsonObject { put("deliver_at", deliverAt?.let(::JsonPrimitive) ?: JsonNull) }.toString()
        return gateway.call(POST, "${BackendEndpoint.MESSAGES}/$id/schedule", body, SendResponseDto.serializer())
            .map { it.toSent() }
    }

    /** Удаление у всех. */
    override suspend fun deleteForEveryone(id: String): BackendResult<Unit> =
        gateway.send(DELETE, "${BackendEndpoint.MESSAGES}/$id", null, binary = false).map { }

    /** Реакция; `null` — снять: поле `emoji` уходит явным `null`. */
    override suspend fun react(id: String, emoji: String?): BackendResult<Unit> {
        // Тело с явным `null` для «снять».
        val body = buildJsonObject { put("emoji", emoji?.let(::JsonPrimitive) ?: JsonNull) }.toString()
        return gateway.send(POST, "${BackendEndpoint.MESSAGES}/$id/reaction", body, binary = false).map { }
    }

    /** Общий закреп. */
    override suspend fun pin(id: String, pinned: Boolean): BackendResult<Unit> {
        // Тело закрепа.
        val body = BackendJson.format.encodeToString(PinRequestDto.serializer(), PinRequestDto(pinned))
        return gateway.send(POST, "${BackendEndpoint.MESSAGES}/$id/pin", body, binary = false).map { }
    }

    /** Просьба переотправить (C-0064). */
    override suspend fun requestRetry(id: String): BackendResult<Boolean> =
        gateway.call(POST, "${BackendEndpoint.MESSAGES}/$id/retry", "{}", RetryQueuedDto.serializer()).map { it.queued }

    /** Просьбы к этому устройству. */
    override suspend fun retries(): BackendResult<List<RetryRequestDto>> {
        // Путь просьб.
        val path = "${BackendEndpoint.MESSAGES}/retries"
        return gateway.call(GET, path, null, RetriesResponseDto.serializer()).map { it.retries }
    }

    /** Новые конверты по просьбе. */
    override suspend fun reseal(
        id: String,
        envelopes: List<EnvelopeOutDto>,
        skip: List<RetryTargetDto>,
    ): BackendResult<Unit> {
        // Тело ответа на просьбу.
        val body = BackendJson.format.encodeToString(ResealRequestDto.serializer(), ResealRequestDto(envelopes, skip))
        return gateway.send(POST, "${BackendEndpoint.MESSAGES}/$id/reseal", body, binary = false).map { }
    }

    /** Значения запросов сообщений. */
    private companion object {
        /** Чтение. */
        const val GET = "GET"

        /** Создание и действия. */
        const val POST = "POST"

        /** Частичное изменение. */
        const val PATCH = "PATCH"

        /** Удаление. */
        const val DELETE = "DELETE"
    }
}
