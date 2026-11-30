/*
 * CallService.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: описывает звонки для экранов и системы: исходящий контакту или по ссылке, входящий (пуш), ответ по
 * ссылке, отбой, управление звонком, «Перезвонить», блок гостя.
 * Зачем: ViewModel и системная часть (:app) работают с интерфейсом; сеть, реле, звук и согласие скрыты внутри.
 * Платный (переводной) звонок не начинается без согласия на облачный ИИ (ERR-0111 iOS), а бесплатный — звонок без
 * перевода — не требует ни согласия, ни денег.
 * Связи: реализует LiveCallEngine; пользуются CallViewModel, CallActivity, InlyMessagingService,
 * IncomingLinkViewModel.
 * Аналог на iOS — CallEngine.swift.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallIncoming
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.services.call.video.CallVideoSurfaces
import kotlinx.coroutines.flow.StateFlow

/** Звонки. */
public interface CallService {
    /** На этом телефоне возможен видеозвонок (камера, H.264, библиотека); кнопка «Видеозвонок» в листе набора. */
    public val supportsVideo: Boolean
        get() = false

    /** Состояние звонка: нет звонка, идёт, закончен. */
    public val state: StateFlow<CallState>

    /** Экраны видео текущего звонка; `null` — видео в звонке нет (этап G). */
    public val videoSurfaces: CallVideoSurfaces?
        get() = null

    /** Исходящий звонок: отказ до начала разговора — в `state.failure`, конец — фазой `Ended`. */
    public suspend fun call(request: CallRequest)

    /** Входящий звонок из пуша сервера: экран ответа и системный звонок. Во время другого звонка — «занято». */
    public suspend fun receiveIncoming(incoming: CallIncoming)

    /** «Ответить» на входящий; `false` — ответ не удался (причина в `state.failure`). */
    public suspend fun answerIncoming(): Boolean

    /** Ответ на ссылку-звонок, открытую в приложении: [peerName] — имя звонящего из ссылки. */
    public suspend fun answerByLink(callId: String, peerName: String?)

    /** Положить трубку, отменить до ответа или отклонить входящий (звонящий услышит «отклонил»). */
    public fun hangUp()

    /** Управление идущим звонком: микрофон, удержание, звук. */
    public fun perform(control: CallControl)

    /** «Перезвонить» с экрана конца: тот же собеседник (по ссылке — по той же). */
    public suspend fun recall()

    /** Закрыть экран конца звонка: состояние «нет звонка». */
    public fun dismissEnded()

    /** Входящий [callId] принят на другом устройстве учётной записи (C-0040): звонок здесь гаснет без экрана конца. */
    public fun answeredElsewhere(callId: String) {}

    /** Блок гостя звонка по ссылке на 24 часа; `true` — сервер принял. */
    public suspend fun blockGuest(): Boolean
}
