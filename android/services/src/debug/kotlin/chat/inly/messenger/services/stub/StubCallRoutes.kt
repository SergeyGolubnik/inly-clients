/*
 * StubCallRoutes.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: отвечает на маршруты звонков без сети: создание (`POST /v1/calls`, идемпотентно по `client_id`), ответ,
 * отклонение, отбой, блок гостя, состояние, ICE-серверы. Сценарий звонка зашит в адрес сокета (`?mode=…`), его
 * разыгрывает StubCallSignalTransport.
 * Зачем: флаг запуска `stubBackend` — проверка исходящего, входящего, звонка по ссылке и отказов на эмуляторе без
 * боевого сервера (блок E паритета). Контакты со специальным кодом приглашения (StubCommunicationRoutes) дают отказы и
 * сценарии: `44444444` — «занят» (409 call_busy), `55555555` — недостижим,
 * `66666666` — не отвечает, `77777777` — отклоняет, `88888888` — связь обрывается один раз, `99999999` — слишком
 * много звонков, `…-novideo` — «телефон без видео» (звонок «Видео» идёт со звуком, экран объясняет), остальным видео
 * доступно: «камера» и «собеседник» — живые кадры-заглушки (StubVideoMedia).
 * Связи: вызывает StubBackendTransport; формат ответов — GlassesVoice `backend/API.md`; DTO — backend/dto.
 */

package chat.inly.messenger.services.stub

import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendRequest
import chat.inly.messenger.services.backend.BackendResponse
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.CallAnswerResponse
import chat.inly.messenger.services.backend.dto.CallCreateBody
import chat.inly.messenger.services.backend.dto.CallCreateResponse
import chat.inly.messenger.services.backend.dto.ErrorDto
import kotlinx.serialization.KSerializer
import java.net.HttpURLConnection

/** Маршруты звонков сервера-заглушки с состоянием в памяти. */
internal class StubCallRoutes {

    /** Звонки по ключу идемпотентности: повтор запроса — тот же звонок. */
    private val byClient = mutableMapOf<String, String>()

    /** Звонки, которые закончились (положили или отклонили). */
    private val ended = mutableSetOf<String>()

    /** Следующий номер звонка. */
    private var counter = 0

    /** Ответ на запрос или `null`, если путь [path] не про звонки. */
    @Synchronized
    fun respond(request: BackendRequest, path: String): BackendResponse? = when {
        path == BackendEndpoint.CALLS -> create(request)
        path.startsWith("${BackendEndpoint.CALLS}/") -> action(request, path.removePrefix("${BackendEndpoint.CALLS}/"))
        else -> null
    }

    /** Создание звонка по сценарию адресата. */
    private fun create(request: BackendRequest): BackendResponse {
        // Тело запроса; без него сервер отвечает 400.
        val body = try {
            BackendJson.format.decodeFromString(CallCreateBody.serializer(), request.body.orEmpty())
        } catch (_: IllegalArgumentException) {
            return refuse(HttpURLConnection.HTTP_BAD_REQUEST, "bad_request")
        }
        // Повтор запроса (потерянный ответ) возвращает тот же звонок.
        val known = byClient[body.clientId]
        // Контакт, которому звоним (сценарий — в конце его id).
        val contact = body.to.contactId.orEmpty()
        return when {
            known != null -> ticket(known, body, repeated = true)
            contact.endsWith(BUSY) -> refuse(HttpURLConnection.HTTP_CONFLICT, "call_busy")
            contact.endsWith(UNREACHABLE) -> refuse(HttpURLConnection.HTTP_CONFLICT, "callee_unreachable")
            contact.endsWith(TOO_MANY) -> refuse(TOO_MANY_REQUESTS, "too_many_calls", retryAfter = RETRY_AFTER_SECONDS)
            else -> {
                counter += 1
                // Телефон без видео — сценарий контакта; обычный звонок снова с видео.
                StubVideoSwitch.unsupported = contact.endsWith(NO_VIDEO)
                // Новый звонок и его сценарий.
                val id = callId(counter)
                byClient[body.clientId] = id
                ticket(id, body, repeated = false, mode = modeOf(body))
            }
        }
    }

    /** Сценарий звонка по адресату. */
    private fun modeOf(body: CallCreateBody): String {
        // Контакт, которому звоним (сценарий — в конце его id).
        val contact = body.to.contactId.orEmpty()
        return when {
            body.to.link == true -> MODE_LINK
            contact.endsWith(NO_ANSWER) -> MODE_NO_ANSWER
            contact.endsWith(DECLINES) -> MODE_DECLINE
            contact.endsWith(FLAKY) -> MODE_FLAKY
            else -> MODE_ANSWER
        }
    }

    /** Билет звонка [id]: адрес реле со сценарием, для ссылки — ссылка и код. */
    private fun ticket(
        id: String,
        body: CallCreateBody,
        repeated: Boolean,
        mode: String = MODE_ANSWER,
    ): BackendResponse {
        // Звонок по ссылке: у него есть ссылка и код.
        val isLink = body.to.link == true
        // Ответ сервера: билет.
        val response = CallCreateResponse(
            callId = id,
            wsUrl = "wss://stub.invalid/v1/calls/$id/ws?mode=${if (repeated) MODE_ANSWER else mode}" +
                (if (body.kind == CallCreateBody.KIND_VIDEO) "&video=1" else ""),
            free = true,
            maxSeconds = MAX_SECONDS,
            code = if (isLink) LINK_CODE else null,
            url = if (isLink) "https://inly.chat/c/$LINK_CODE" else null,
        )
        return ok(CallCreateResponse.serializer(), response, if (repeated) HttpURLConnection.HTTP_OK else CREATED)
    }

    /** Действия над звонком: `answer`, `decline`, `hangup`, `cancel`, `block`, `GET` состояния. */
    private fun action(request: BackendRequest, rest: String): BackendResponse {
        // Звонок и действие над ним.
        val id = rest.substringBefore('/')
        val action = rest.substringAfter('/', missingDelimiterValue = "")
        return when {
            request.method == "GET" && action == "ice_servers" ->
                BackendResponse(HttpURLConnection.HTTP_OK, ICE_SERVERS)
            request.method == "GET" -> state(id)
            action == "answer" -> ok(
                CallAnswerResponse.serializer(),
                CallAnswerResponse("wss://stub.invalid/v1/calls/$id/ws?mode=$MODE_ANSWERED"),
            )
            action == "block" -> BackendResponse(HttpURLConnection.HTTP_OK, """{"blocked":true}""")
            else -> {
                ended += id
                BackendResponse(HttpURLConnection.HTTP_OK, """{"ok":true}""")
            }
        }
    }

    /** Состояние звонка: пока никто не положил — звонит. */
    private fun state(id: String): BackendResponse = BackendResponse(
        HttpURLConnection.HTTP_OK,
        if (id in ended) """{"state":"ended","end_reason":"cancelled"}""" else """{"state":"ringing"}""",
    )

    /** Идентификатор звонка номер [number] в виде UUID. */
    private fun callId(number: Int): String = "00000000-0000-4000-8000-%012d".format(number)

    /** Ответ [status] с телом [value]. */
    private fun <T> ok(serializer: KSerializer<T>, value: T, status: Int = HttpURLConnection.HTTP_OK): BackendResponse =
        BackendResponse(status, BackendJson.format.encodeToString(serializer, value))

    /** Отказ с кодом контракта и паузой повтора. */
    private fun refuse(status: Int, code: String, retryAfter: Int? = null): BackendResponse {
        // Тело отказа: код, текст для старых сборок и пауза.
        val dto = ErrorDto(code = code, error = code, retryAfterSeconds = retryAfter)
        return BackendResponse(status, BackendJson.format.encodeToString(ErrorDto.serializer(), dto))
    }

    /** Постоянные значения заглушки. */
    private companion object {
        /** Конец id контакта, который «занят». */
        const val BUSY = "-busy"

        /** Конец id контакта, до которого не дозвониться. */
        const val UNREACHABLE = "-unreachable"

        /** Конец id контакта, которому «слишком много звонков». */
        const val TOO_MANY = "-toomany"

        /** Конец id контакта, который не отвечает. */
        const val NO_ANSWER = "-silent"

        /** Конец id контакта, который отклоняет. */
        const val DECLINES = "-declines"

        /** Конец id контакта, у которого один раз обрывается связь. */
        const val FLAKY = "-flaky"

        /** Конец id контакта, чей телефон «не умеет видео». */
        const val NO_VIDEO = "-novideo"

        /** ICE-серверы образца контракта: публичный STUN и таймаут. */
        const val ICE_SERVERS =
            """{"ice_servers":[{"urls":["stun:stun.l.google.com:19302"]}],"ice_timeout_s":8,"relay_fallback":true}"""

        /** Сценарий: собеседник отвечает через пару секунд. */
        const val MODE_ANSWER = "answer"

        /** Сценарий: мы ответили на входящий или на ссылку. */
        const val MODE_ANSWERED = "answered"

        /** Сценарий: звонок по ссылке, гость открывает её через несколько секунд. */
        const val MODE_LINK = "link"

        /** Сценарий: никто не отвечает. */
        const val MODE_NO_ANSWER = "noanswer"

        /** Сценарий: собеседник отклоняет. */
        const val MODE_DECLINE = "decline"

        /** Сценарий: ответили, потом один раз обрывается связь. */
        const val MODE_FLAKY = "flaky"

        /** Код ссылки-звонка образца контракта. */
        const val LINK_CODE = "7K2M9QXA"

        /** Предел звонка, секунд (образец контракта: 240 минут). */
        const val MAX_SECONDS = 14_400

        /** Статус «создано». */
        const val CREATED = 201

        /** Статус «слишком много запросов». */
        const val TOO_MANY_REQUESTS = 429

        /** Пауза повтора при «слишком много звонков», секунд. */
        const val RETRY_AFTER_SECONDS = 45
    }
}
