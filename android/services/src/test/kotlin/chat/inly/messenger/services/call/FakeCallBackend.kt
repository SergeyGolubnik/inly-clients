/*
 * FakeCallBackend.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: заменяет сервер звонков в тестах движка: записывает обращения и отвечает так, как задал тест; ответы
 * можно задержать (отбой во время создания звонка, ERR-0131, и ответа на входящий, ERR-0268).
 * Зачем: порядок «создали → реле → отбой» и гонки отбоя проверяются без сети.
 * Связи: подменяет CallBackend; используют тесты LiveCallEngine*.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.call.video.VideoIceConfig

/** Сервер звонков в памяти. */
internal class FakeCallBackend : CallBackend {
    /** Билет по умолчанию: контакт, без ссылки. */
    fun ticket(link: String? = null, code: String? = null): CallTicket = CallTicket(
        callId = CALL_ID,
        state = "created",
        relayUrl = RELAY_URL,
        link = link,
        code = code,
        maxSeconds = 14_400,
    )

    /** Ответ на создание звонка; тест подменяет (в том числе задерживает). */
    var onCreate: suspend (CallRequest) -> BackendResult<CallTicket> = { _ ->
        BackendResult.Success(ticket())
    }

    /** Ответ на «ответить»; тест подменяет. */
    var onAnswer: suspend (String) -> BackendResult<String> = { BackendResult.Success(RELAY_URL) }

    /** Состояние звонка на сервере; тест подменяет. */
    var onState: suspend (String) -> BackendResult<CallServerState> = {
        BackendResult.Success(CallServerState(state = "ringing"))
    }

    /** Токен реле. */
    var token: BackendResult<String> = BackendResult.Success(TOKEN)

    /** Заявки на создание звонка по порядку. */
    val created = mutableListOf<CallRequest>()

    /** Звонки, на которые ответили. */
    val answered = mutableListOf<String>()

    /** Звонки, которые отклонили. */
    val declined = mutableListOf<String>()

    /** Звонки, которые положили. */
    val hungUp = mutableListOf<String>()

    /** Звонки, чьих гостей заблокировали. */
    val blocked = mutableListOf<String>()

    /** Создаёт звонок. */
    override suspend fun create(request: CallRequest): BackendResult<CallTicket> {
        created += request
        return onCreate(request)
    }

    /** Отвечает. */
    override suspend fun answer(callId: String): BackendResult<String> {
        answered += callId
        return onAnswer(callId)
    }

    /** Отклоняет. */
    override suspend fun decline(callId: String) {
        declined += callId
    }

    /** Кладёт трубку. */
    override suspend fun hangup(callId: String) {
        hungUp += callId
    }

    /** Состояние звонка. */
    override suspend fun state(callId: String): BackendResult<CallServerState> = onState(callId)

    /** Блок гостя. */
    override suspend fun blockPeer(callId: String): BackendResult<Unit> {
        blocked += callId
        return BackendResult.Success(Unit)
    }

    /** Токен реле. */
    override suspend fun relayToken(): BackendResult<String> = token

    /** ICE-серверы для видео; тест подменяет. */
    var onIceServers: suspend (String) -> BackendResult<VideoIceConfig> = {
        BackendResult.Success(VideoIceConfig.fallback())
    }

    /** ICE-серверы звонка. */
    override suspend fun iceServers(callId: String): BackendResult<VideoIceConfig> = onIceServers(callId)

    /** Значения фейка. */
    companion object {
        /** Звонок теста. */
        const val CALL_ID = "0b8f3c1a-2d4e-4f60-9a7b-8c9d0e1f2a3b"

        /** Адрес реле теста. */
        const val RELAY_URL = "wss://example.test/v1/calls/0b8f3c1a-2d4e-4f60-9a7b-8c9d0e1f2a3b/ws"

        /** Токен устройства. */
        const val TOKEN = "device-token"

        /** Отказ сервера с кодом. */
        fun refusal(status: Int, code: String): BackendResult.Failure =
            BackendResult.Failure(BackendError.Http(status, BackendErrorCode.fromRaw(code), "", null))
    }
}
