/*
 * LiveCallEngine.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: один звонок на этом телефоне — исходящий (контакт или ссылка), входящий от контакта (пуш → экран ответа
 * и системный звонок) или ответ по ссылке в приложении: создаёт звонок на сервере, держит сокет сигналинга, запускает
 * WebRTC после ответа. Переходы состояний делает сервер (`state` в сокете), здесь — их отражение.
 * Расширения: CallEngineOutgoing, CallEngineIncoming, CallEngineSignal, CallEngineMedia, CallEngineEnd.
 * Зачем: деньги только на сервере (секунды — от реле, ADR-0028 iOS): приложение не считает минуты и не списывает;
 * переводной (платный) звонок не начинается без согласия на облачный ИИ (ERR-0111 iOS); после каждого `await` старта
 * проверяется, не положили ли трубку (ERR-0131, ERR-0268 iOS).
 * Связи: CallBackend, CallSignalTransport, AudioPipeline (liveAudio), CallSystem (Telecom, :app), CallEnvironment;
 * тест — LiveCallEngineTest. Аналог на iOS — CallEngine.swift.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.models.call.CallIncoming
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.services.audio.AudioInputPreference
import chat.inly.messenger.services.audio.AudioPipeline
import chat.inly.messenger.services.call.video.CallVideoSurfaces
import chat.inly.messenger.services.call.video.VideoCallSession
import chat.inly.messenger.services.call.video.VideoMediaProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Движок звонка.
 *
 * @property backend сервер звонков.
 * @property audio звук звонка: общие маршрут, фокус и гарнитура (одновременно работает один разговор).
 * @property signalTransport новый сокет сигналинга на каждый звонок.
 * @property env то, что нужно от остального приложения: микрофон, согласие, кошелёк, имена.
 * @property system системный звонок (Telecom); [NoCallSystem] — без него.
 * @property scope область приложения на главном диспетчере: звук конвейера трогается с главного потока.
 * @property clock монотонные часы: отметки ответа и конца звонка, опросы сервера.
 * @property videoProvider «железо» видео (камера, WebRTC, кодеки); `null` — видеозвонков нет в этой сборке.
 */
internal class LiveCallEngine(
    val backend: CallBackend,
    val audio: AudioPipeline,
    val signalTransport: () -> CallSignalTransport,
    val env: CallEnvironment,
    val system: CallSystem,
    val scope: CoroutineScope,
    val clock: Clock,
    val videoProvider: VideoMediaProvider? = null,
) : CallService {
    /** Изменяемое состояние звонка. */
    val mutableState = MutableStateFlow(CallState())

    /** Состояние звонка. */
    override val state: StateFlow<CallState> = mutableState.asStateFlow()

    /** Клиент сокета текущего звонка: по нему идут только сигналы (ADR-033). */
    var relay: CallSignalClient? = null

    /** Звонок на сервере (id, ссылка, предел). */
    var ticket: CallTicket? = null

    /** Ключ звонка в системе (Telecom); `null` — звонок идёт без системы. */
    var systemKey: String? = null

    /** Видео текущего звонка (этап G); `null` — видео не создано. */
    var video: VideoCallSession? = null

    /** Видеозвонок возможен на этом телефоне. */
    override val supportsVideo: Boolean
        get() = videoProvider?.isSupported == true

    /** Экраны видео текущего звонка. */
    override val videoSurfaces: CallVideoSurfaces?
        get() = video?.surfaces

    /** Предпочтение маршрута звука в этом звонке. */
    var routePreference = AudioInputPreference.CALL

    /** Корутины текущего звонка: опросы, звук, циклы; отменяются в конце. */
    var callJob: Job? = null

    /** Область корутин текущего звонка: дочерняя области приложения, её закрывает конец звонка. */
    var callScope: CoroutineScope = scope

    /** Звук текущего разговора: маршрут и фокус; отдельно от звонка — удержание останавливает только звук. */
    var mediaJob: Job? = null

    /** Опрос сервера, пока входящий звонит. */
    var incomingWatch: Job? = null

    /** Опрос сервера, пока связь с реле восстанавливается. */
    var reconnectWatch: Job? = null

    /** Исходящий звонок. */
    override suspend fun call(request: CallRequest) {
        startOutgoing(request)
    }

    /** Входящий звонок из пуша. */
    override suspend fun receiveIncoming(incoming: CallIncoming) {
        acceptIncoming(incoming)
    }

    /** Входящий принят на другом устройстве учётной записи. */
    override fun answeredElsewhere(callId: String) {
        scope.launch { endAnsweredElsewhere(callId) }
    }

    /** «Ответить» на входящий. */
    override suspend fun answerIncoming(): Boolean = answerRinging()

    /** Ответ на ссылку-звонок. */
    override suspend fun answerByLink(callId: String, peerName: String?) {
        answerLinkCall(callId, peerName)
    }

    /** Положить трубку. */
    override fun hangUp() {
        hangUpCall()
    }

    /** Управление звонком. */
    override fun perform(control: CallControl) {
        applyControl(control)
    }

    /** «Перезвонить». */
    override suspend fun recall() {
        recallLast()
    }

    /** Закрыть экран конца. */
    override fun dismissEnded() {
        closeEnded()
    }

    /** Блок гостя звонка. */
    override suspend fun blockGuest(): Boolean = blockLinkGuest()
}
