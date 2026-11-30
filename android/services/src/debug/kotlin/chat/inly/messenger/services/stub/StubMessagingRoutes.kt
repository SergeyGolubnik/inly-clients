/*
 * StubMessagingRoutes.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: отвечает на маршруты сообщений без сети: лента (`GET /v1/messages?since&limit`), отправка (идемпотентно
 * по `client_id`), квитанции, правка, удаление у всех, реакция, закреп, перевод, вложения (создание, части, чтение,
 * «сохранил»). Слова в тексте дают отказы: «reject» — 422 `message_rejected`, «blocked» — 409 `peer_blocked`.
 * Зачем: флаг запуска `stubBackend` — проверка переписки, вложений и голосовых на эмуляторе без боевого сервера
 * (блок H паритета); собеседника играет StubPeerReplies.
 * Связи: вызывает StubBackendTransport; формат ответов — GlassesVoice `backend/API.md`; DTO — backend/dto/MessageDto.
 */

package chat.inly.messenger.services.stub

import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendRequest
import chat.inly.messenger.services.backend.BackendResponse
import chat.inly.messenger.services.backend.dto.AckRequestDto
import chat.inly.messenger.services.backend.dto.ActionResponseDto
import chat.inly.messenger.services.backend.dto.AttachmentCreateDto
import chat.inly.messenger.services.backend.dto.AttachmentSlotDto
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.EditRequestDto
import chat.inly.messenger.services.backend.dto.ErrorDto
import chat.inly.messenger.services.backend.dto.FeedAttachmentDto
import chat.inly.messenger.services.backend.dto.FeedItemDto
import chat.inly.messenger.services.backend.dto.FeedResponseDto
import chat.inly.messenger.services.backend.dto.MessagePrivacyRequestDto
import chat.inly.messenger.services.backend.dto.MessagePrivacyResponseDto
import chat.inly.messenger.services.backend.dto.MessagePrivacyValuesDto
import chat.inly.messenger.services.backend.dto.PartResponseDto
import chat.inly.messenger.services.backend.dto.PinRequestDto
import chat.inly.messenger.services.backend.dto.SendRequestDto
import chat.inly.messenger.services.backend.dto.SendResponseDto
import kotlinx.serialization.KSerializer
import java.net.HttpURLConnection
import java.util.Base64
import java.util.UUID

/**
 * Маршруты сообщений заглушки.
 *
 * @property push отправка кадра в канал устройства (`sync`, «печатает…»).
 */
internal class StubMessagingRoutes(private val push: (String) -> Unit) {
    /** Лента и файлы. */
    private val log = StubMessageLog()

    /** Файлы вложений. */
    private val files = StubAttachmentFiles()

    /** Приватность сообщений: по умолчанию всё включено. */
    private var privacyValues = MessagePrivacyValuesDto()

    /** Собеседник. */
    private val peer = StubPeerReplies(log, files, push)

    /** Ответ на запрос или `null`, если путь [path] (с запросом после `?`) не из сообщений. */
    fun respond(request: BackendRequest, path: String): BackendResponse? {
        // Путь без запроса.
        val route = path.substringBefore('?')
        // Строка запроса.
        val query = path.substringAfter('?', missingDelimiterValue = "")
        return when {
            route == BackendEndpoint.MESSAGES -> if (request.method == "GET") feed(query) else send(request)
            route == BackendEndpoint.MESSAGES_ACK -> ack(request)
            route == BackendEndpoint.MESSAGES_SETTINGS -> privacy(request)
            route == BackendEndpoint.MESSAGE_ATTACHMENTS -> createAttachment(request)
            route.startsWith("${BackendEndpoint.MESSAGE_ATTACHMENTS}/") ->
                attachment(request, route.removePrefix("${BackendEndpoint.MESSAGE_ATTACHMENTS}/"))
            route.startsWith("${BackendEndpoint.MESSAGES}/") ->
                message(request, route.removePrefix("${BackendEndpoint.MESSAGES}/"))
            else -> null
        }
    }

    /** Приватность сообщений: `GET` отдаёт, `PATCH` меняет только заданные поля и отдаёт итог. */
    private fun privacy(request: BackendRequest): BackendResponse {
        if (request.method == "PATCH") {
            // Изменения из тела; нечитаемое тело — плохой запрос.
            val change = decode(MessagePrivacyRequestDto.serializer(), request) ?: return badRequest()
            privacyValues = MessagePrivacyValuesDto(
                readReceipts = change.readReceipts ?: privacyValues.readReceipts,
                lastSeen = change.lastSeen ?: privacyValues.lastSeen,
            )
        }
        return ok(MessagePrivacyResponseDto.serializer(), MessagePrivacyResponseDto(privacyValues))
    }

    /** Лента с номера `since` не больше `limit` записей. */
    private fun feed(query: String): BackendResponse {
        // Параметры запроса, номер, с которого читать, и страница ленты.
        val pairs = query.split('&').filter { '=' in it }
        val params = pairs.associate { it.substringBefore('=') to it.substringAfter('=') }
        val since = params["since"]?.toLongOrNull() ?: 0L
        val page = log.since(since, params["limit"]?.toIntOrNull() ?: DEFAULT_LIMIT)
        val response = FeedResponseDto(page, next = page.lastOrNull()?.seq ?: since, more = false)
        return ok(FeedResponseDto.serializer(), response)
    }

    /** Отправка: повтор того же `client_id` возвращает ту же запись. */
    private fun send(request: BackendRequest): BackendResponse {
        // Тело запроса.
        val body = decode(SendRequestDto.serializer(), request) ?: return badRequest()
        log.byClientId(body.clientId)?.let { return ok(SendResponseDto.serializer(), SendResponseDto(it.id, it.seq)) }
        refusalFor(body.text.orEmpty())?.let { return it }
        // Описание загруженного вложения.
        val attached = body.attachmentId?.let(files::slot)
        // Добавленная запись.
        val item = log.add(
            FeedItemDto(
                id = UUID.randomUUID().toString(),
                seq = 0,
                contactId = body.contactId,
                direction = "out",
                clientId = body.clientId,
                text = body.text?.ifEmpty { null },
                replyTo = body.replyTo,
                forwarded = body.forwarded,
                createdAt = System.currentTimeMillis() / MILLIS_PER_SECOND,
                attachment = attached,
            ),
        )
        peer.answer(item)
        return ok(SendResponseDto.serializer(), SendResponseDto(item.id, item.seq))
    }

    /** Отказы по слову в тексте. */
    private fun refusalFor(text: String): BackendResponse? = when {
        "reject" in text.lowercase() -> refuse(STATUS_UNPROCESSABLE, "message_rejected")
        "blocked" in text.lowercase() -> refuse(HttpURLConnection.HTTP_CONFLICT, "peer_blocked")
        else -> null
    }

    /** Квитанции получателя: доставлено и прочитано. */
    private fun ack(request: BackendRequest): BackendResponse {
        // Тело запроса.
        val body = decode(AckRequestDto.serializer(), request) ?: return badRequest()
        // Сейчас, секунды Unix.
        val now = System.currentTimeMillis() / MILLIS_PER_SECOND
        body.ids.forEach { id ->
            log.update(id) { it.copy(deliveredAt = it.deliveredAt ?: now, readAt = if (body.read) now else it.readAt) }
        }
        return ok(ActionResponseDto.serializer(), ActionResponseDto())
    }

    /** Действия над записью: правка, удаление, реакция, закреп, перевод. */
    private fun message(request: BackendRequest, rest: String): BackendResponse {
        // Идентификатор записи или вложения.
        val id = rest.substringBefore('/')
        // Действие над записью.
        val action = rest.substringAfter('/', missingDelimiterValue = "")
        log.find(id) ?: return refuse(HttpURLConnection.HTTP_NOT_FOUND, "not_found")
        return when {
            request.method == "PATCH" -> edit(request, id)
            request.method == "DELETE" -> {
                log.update(id) { it.copy(deleted = true, text = null, attachment = null) }
                push(SYNC_FRAME.format(log.lastSeq()))
                ok(ActionResponseDto.serializer(), ActionResponseDto())
            }
            action == "reaction" -> react(request, id)
            action == "pin" -> pin(request, id)
            else -> refuse(HttpURLConnection.HTTP_NOT_FOUND, "not_found")
        }
    }

    /** Новый текст записи. */
    private fun edit(request: BackendRequest, id: String): BackendResponse {
        // Тело запроса.
        val body = decode(EditRequestDto.serializer(), request) ?: return badRequest()
        // Сейчас, секунды Unix.
        val now = System.currentTimeMillis() / MILLIS_PER_SECOND
        log.update(id) { it.copy(text = body.text, editedAt = now) }
        return ok(ActionResponseDto.serializer(), ActionResponseDto())
    }

    /** Реакция: тело `{ "emoji": "…" }` или пустое — снять. */
    private fun react(request: BackendRequest, id: String): BackendResponse {
        // Реакция или пусто.
        val emoji = request.body.orEmpty().substringAfter("\"emoji\":\"", "").substringBefore('"').ifEmpty { null }
        log.update(id) { it.copy(reactions = it.reactions.copy(mine = emoji)) }
        return ok(ActionResponseDto.serializer(), ActionResponseDto())
    }

    /** Закреп: общий для пары. */
    private fun pin(request: BackendRequest, id: String): BackendResponse {
        // Тело запроса.
        val body = decode(PinRequestDto.serializer(), request) ?: return badRequest()
        log.update(id) { it.copy(pinned = body.pinned) }
        return ok(ActionResponseDto.serializer(), ActionResponseDto())
    }

    /** Новое место под файл. */
    private fun createAttachment(request: BackendRequest): BackendResponse {
        // Тело запроса.
        val body = decode(AttachmentCreateDto.serializer(), request) ?: return badRequest()
        // Идентификатор записи или вложения.
        val id = files.openSlot(
            FeedAttachmentDto(
                id = "",
                kind = body.kind,
                mime = body.mime,
                name = body.name,
                size = body.size,
                durationMs = body.durationMs,
                width = body.width,
                height = body.height,
            ),
        )
        return ok(AttachmentSlotDto.serializer(), AttachmentSlotDto(id, PART_BYTES))
    }

    /** Часть, чтение и «сохранил у себя» вложения. */
    private fun attachment(request: BackendRequest, rest: String): BackendResponse {
        // Идентификатор записи или вложения.
        val id = rest.substringBefore('/')
        return when {
            request.method == "PUT" -> {
                // Файл набрал заявленный размер.
                val complete = files.append(id, Base64.getDecoder().decode(request.body.orEmpty()))
                // Сколько байт получено.
                val received = files.file(id)?.size?.toLong() ?: 0L
                ok(PartResponseDto.serializer(), PartResponseDto(received = received, complete = complete))
            }
            request.method == "GET" -> files.file(id)
                ?.let { BackendResponse(HttpURLConnection.HTTP_OK, Base64.getEncoder().encodeToString(it)) }
                ?: refuse(HttpURLConnection.HTTP_NOT_FOUND, "not_found")
            request.method == "DELETE" -> {
                files.erase(id)
                ok(ActionResponseDto.serializer(), ActionResponseDto())
            }
            else -> refuse(HttpURLConnection.HTTP_NOT_FOUND, "not_found")
        }
    }

    /** Тело запроса или `null`, если оно не разбирается. */
    private fun <T> decode(serializer: KSerializer<T>, request: BackendRequest): T? = try {
        BackendJson.format.decodeFromString(serializer, request.body.orEmpty())
    } catch (_: IllegalArgumentException) {
        null
    }

    /** Успешный ответ. */
    private fun <T> ok(serializer: KSerializer<T>, value: T): BackendResponse =
        BackendResponse(HttpURLConnection.HTTP_OK, BackendJson.format.encodeToString(serializer, value))

    /** Отказ с кодом. */
    private fun refuse(status: Int, code: String): BackendResponse = BackendResponse(
        status,
        BackendJson.format.encodeToString(ErrorDto.serializer(), ErrorDto(code = code, error = code)),
    )

    /** Отказ «плохой запрос». */
    private fun badRequest(): BackendResponse = refuse(HttpURLConnection.HTTP_BAD_REQUEST, "bad_request")

    /** Значения заглушки. */
    private companion object {
        /** Сколько записей в странице ленты, если запрос не сказал. */
        const val DEFAULT_LIMIT = 200

        /** Миллисекунд в секунде. */
        const val MILLIS_PER_SECOND = 1_000L

        /** Размер части файла, который называет заглушка: 768 КБ, как сервер. */
        const val PART_BYTES = 786_432

        /** Код «сообщение отклонено модерацией». */
        const val STATUS_UNPROCESSABLE = 422

        /** Кадр «в ленте новое» с номером. */
        const val SYNC_FRAME = """{"type":"sync","seq":%d}"""
    }
}
