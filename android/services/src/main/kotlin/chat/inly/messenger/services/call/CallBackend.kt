/*
 * CallBackend.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: описывает маршруты звонков сервера для движка: создать звонок, ответить, отклонить, положить, узнать
 * состояние, заблокировать гостя звонка, ICE-серверы видео, токен для сокета сигналинга.
 * Зачем: движок проверяется на фейке (FakeCallBackend) — порядок «создали → реле → отбой» и гонки отбоя с ответом
 * сервера (ERR-0131, ERR-0268 iOS) не требуют сети.
 * Связи: реализует HttpCallBackend (маршруты через AuthorizedGateway), StubCallRoutes — в отладочной заглушке;
 * пользуется LiveCallEngine. Аналог на iOS — CallBackendProviding.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.call.video.VideoIceConfig

/** Сервер звонков. */
internal interface CallBackend {
    /** Создаёт звонок; повтор с тем же `clientId` возвращает тот же звонок. */
    suspend fun create(request: CallRequest): BackendResult<CallTicket>

    /** Отвечает на звонок и возвращает адрес реле. */
    suspend fun answer(callId: String): BackendResult<String>

    /** Отклоняет входящий; повторять безопасно. */
    suspend fun decline(callId: String)

    /** Кладёт трубку или отменяет до ответа; повторять безопасно. */
    suspend fun hangup(callId: String)

    /** Состояние звонка на сервере. */
    suspend fun state(callId: String): BackendResult<CallServerState>

    /** Блокирует собеседника звонка по ссылке на 24 часа (гостя). */
    suspend fun blockPeer(callId: String): BackendResult<Unit>

    /** ICE-серверы живого звонка для видео; отказ (`video_off`, звонок закончен) — видео нет. */
    suspend fun iceServers(callId: String): BackendResult<VideoIceConfig>

    /** Токен устройства для подпротокола реле (с регистрацией, если её ещё не было). */
    suspend fun relayToken(): BackendResult<String>
}
