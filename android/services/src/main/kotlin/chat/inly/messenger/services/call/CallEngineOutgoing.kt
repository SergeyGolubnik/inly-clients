/*
 * CallEngineOutgoing.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: исходящий звонок движка — проверки до набора (микрофон, согласие и деньги для переводного), создание
 * звонка на сервере, подключение сокета сигналинга; «Перезвонить».
 * Зачем: после каждого `await` проверяется, не положили ли трубку: отбой во время создания звонка закрывает уже
 * созданный на сервере звонок (ERR-0131 iOS); создание идемпотентно по `client_id` (ERR-0218).
 * Связи: расширения LiveCallEngine; CallBackend, CallEnvironment, CallSystem.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.call.CallFailure
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.models.call.CallRole
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import java.util.UUID

/** Исходящий звонок: контакту или по ссылке. */
internal suspend fun LiveCallEngine.startOutgoing(request: CallRequest) {
    if (mutableState.value.phase.isLive) return
    resetCall(CallRole.CALLER, request = request)
    if (!env.microphoneGranted()) return fail(CallFailure.MicrophoneDenied)
    // Имя собеседника для системы; системный звонок или его отсутствие (звонок идёт и так).
    val name = env.peerName((request.target as? CallTarget.Contact)?.id, false)
    val key = UUID.randomUUID().toString()
    if (system.reportOutgoing(key, name)) systemKey = key
    createAndConnect(request)
}

/** Создаёт звонок на сервере и подключает реле; отбой в любой момент закрывает созданное. */
private suspend fun LiveCallEngine.createAndConnect(request: CallRequest) {
    // Звонок на сервере; отказ кончает попытку.
    val created = when (val result = backend.create(request)) {
        is BackendResult.Failure -> return retryWithoutVideo(request, result.error)
            ?: failIfStarting(result.error.toCallFailure())
        is BackendResult.Success -> result.value
    }
    // Трубку положили, пока шёл запрос: звонок уже создан на сервере — закрыть и там.
    if (mutableState.value.phase != CallPhase.Starting) return backend.hangup(created.callId)
    ticket = created
    mutableState.value = mutableState.value.copy(
        callId = created.callId,
        linkUrl = created.link,
        linkCode = created.code,
    )
    AppLog.note("звонок: создан ${created.callId.take(ID_PREFIX)}")
    connectCreated(created)
}

/**
 * Сервер выключил видеозвонки (`503 video_off`): звонок «Видео» начинается заново как обычный, со звуком (этап G).
 *
 * @return `null` — это не тот случай, отказ разбирается как обычно; `Unit` — звонок продолжен со звуком.
 */
private suspend fun LiveCallEngine.retryWithoutVideo(request: CallRequest, error: BackendError): Unit? {
    if (!request.video || (error as? BackendError.Http)?.code != BackendErrorCode.VIDEO_OFF) return null
    AppLog.note("звонок: сервер выключил видео — звонок со звуком")
    // Заявка без видео.
    val audio = request.copy(video = false)
    mutableState.value = mutableState.value.copy(request = audio)
    createAndConnect(audio)
    return Unit
}

/** Токен устройства и реле созданного звонка; «вызываем». */
private suspend fun LiveCallEngine.connectCreated(created: CallTicket) {
    // Токен устройства для подпротокола реле; отказ кончает попытку.
    val token = (backend.relayToken() as? BackendResult.Success)?.value
        ?: return failIfStarting(CallFailure.Network)
    if (mutableState.value.phase != CallPhase.Starting) return
    connectSignal(created.relayUrl, token)
    mutableState.value = mutableState.value.copy(phase = CallPhase.Ringing)
}

/** Отказ, если звонок ещё готовится: после отбоя (конец уже показан) ошибка не нужна. */
private fun LiveCallEngine.failIfStarting(failure: CallFailure) {
    if (mutableState.value.phase == CallPhase.Starting) fail(failure)
}

/** «Перезвонить»: тот же собеседник (по ссылке — та же ссылка), новый `client_id`. */
internal suspend fun LiveCallEngine.recallLast() {
    // Состояние: звонок ещё идёт — перезванивать нечего.
    val current = mutableState.value
    if (current.phase.isLive) return
    // Последняя заявка: по ней перезваниваем.
    val last = current.request ?: return
    // Новая заявка: тот же адресат, новый ключ идемпотентности.
    var next = last.copy(clientId = UUID.randomUUID().toString().lowercase())
    val code = current.linkCode
    if (last.target is CallTarget.Link && code != null) next = next.copy(target = CallTarget.Link(code))
    startOutgoing(next)
}

/** Блок гостя звонка по ссылке на 24 часа. */
internal suspend fun LiveCallEngine.blockLinkGuest(): Boolean {
    // Звонок, чьего гостя блокируем.
    val callId = mutableState.value.callId ?: ticket?.callId ?: return false
    return backend.blockPeer(callId) is BackendResult.Success
}

/** Сколько символов id звонка попадает в журнал. */
private const val ID_PREFIX = 8
