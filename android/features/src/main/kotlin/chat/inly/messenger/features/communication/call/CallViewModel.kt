/*
 * CallViewModel.kt
 * Inly Android · Общение · Звонок · ViewModel
 *
 * Что делает: экран звонка поверх движка: стадия (соединяемся / ждём гостя по ссылке с QR / вызываем / идёт / связь
 * восстанавливается / завершён), имя и фото собеседника, таймер, плашки, панель (микрофон, звук, «Завершить»), итог
 * звонка с причиной и «Перезвонить» по той же ссылке, блок гостя.
 * Зачем: один экран для всех видов звонка (план «Общение» §5); модель не копирует состояние движка, а вычисляет
 * поверх него (ADR-0009 iOS). Таймер идёт раз в секунду от монотонных часов; длительность в конце не растёт (ERR-0217
 * iOS).
 * Связи: CallService (:services), CommunicationService и CommunicationPreferences (имя и фото), AvatarService;
 * показывает CallScreen; тексты — presentation/CallDisplay. Аналог на iOS — CallViewModel.swift.
 */

package chat.inly.messenger.features.communication.call

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.features.communication.call.presentation.displayText
import chat.inly.messenger.features.communication.call.presentation.formatDuration
import chat.inly.messenger.features.communication.presentation.initialsOf
import chat.inly.messenger.features.communication.presentation.nameOf
import chat.inly.messenger.models.call.CallFailure
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRole
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.services.call.CallControl
import chat.inly.messenger.services.call.CallRoute
import chat.inly.messenger.services.call.CallService
import chat.inly.messenger.services.call.CallState
import chat.inly.messenger.services.call.video.CallVideoState
import chat.inly.messenger.services.communication.AvatarService
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * ViewModel экрана звонка.
 *
 * @property calls звонки.
 * @property communication контакты: фото собеседника.
 * @property preferences метки контактов на телефоне.
 * @property avatars фото контактов.
 * @property clock монотонные часы: таймер разговора.
 * @property locale язык интерфейса: оставлен, чтобы не менять вызовы экрана.
 */
@Suppress("TooManyFunctions") // намерения экрана: одно касание — одна функция; состояние считается в двух
public class CallViewModel(
    private val calls: CallService,
    private val communication: CommunicationService,
    private val preferences: CommunicationPreferences,
    private val avatars: AvatarService,
    private val clock: Clock,
    @Suppress("UnusedPrivateProperty") // язык интерфейса: оставлен, чтобы не менять вызовы экрана
    private val locale: () -> Locale = Locale::getDefault,
) : ViewModel() {
    /** Гость звонка заблокирован: кнопка блока скрывается (на один звонок). */
    private val blockedGuestSerial = MutableStateFlow<Int?>(null)

    /** Время раз в секунду: таймер разговора идёт, пока экран подписан. */
    private val ticks: Flow<Long> = flow {
        while (true) {
            emit(clock.nowMillis())
            delay(TICK_MILLIS)
        }
    }

    /** Время для экрана: тикает только в разговоре — иначе одно значение, лишней работы нет. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val now: Flow<Long> = calls.state
        .map { it.answeredAtMillis != null && (it.phase == CallPhase.Active || it.phase == CallPhase.Reconnecting) }
        .distinctUntilChanged()
        .flatMapLatest { timed -> if (timed) ticks else flowOf(clock.nowMillis()) }

    /** Фото собеседника-контакта текущего звонка. */
    private val photo: Flow<AvatarPhoto?> = combine(calls.state, communication.state) { call, contacts ->
        contacts.contacts.firstOrNull { it.id == call.peerContactId }
    }.map { contact -> contact?.let { avatars.contactPhoto(it) } }

    /** Состояние экрана. */
    public val uiState: StateFlow<CallUiState> = combine(
        calls.state,
        preferences.prefs,
        photo,
        blockedGuestSerial,
        now,
    ) { call, prefs, contactPhoto, blocked, now -> stateOf(call, prefs.names, contactPhoto, blocked, now) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            stateOf(calls.state.value, preferences.prefs.value.names, null, null, clock.nowMillis()),
        )

    /** «Ответить» на входящий. */
    public fun onAnswer() {
        viewModelScope.launch { calls.answerIncoming() }
    }

    /** «Отклонить» входящий, «Завершить» и «Отменить»: одно движение — положить трубку. */
    public fun onHangUp() {
        calls.hangUp()
    }

    /** «Звук выкл.» / «Звук вкл.». */
    public fun onToggleMute() {
        calls.perform(CallControl.Mute(!calls.state.value.isMuted))
    }

    /** Кнопка «Видео»: моя камера включается или выключается (разрешение экран уже получил). */
    public fun onToggleCamera() {
        calls.perform(CallControl.Camera(!calls.state.value.video.cameraOn))
    }

    /** «Сменить камеру» на своём превью. */
    public fun onSwitchCamera() {
        calls.perform(CallControl.SwitchCamera)
    }

    /** Камеру не разрешили: плашка «Открыть настройки». */
    public fun onCameraDenied() {
        calls.perform(CallControl.CameraDenied)
    }

    /** Экран звонка ушёл с виду ([foreground] `false`) или вернулся: камера в фоне выключается, звонок идёт. */
    public fun onForeground(foreground: Boolean) {
        calls.perform(CallControl.AppForeground(foreground))
    }

    /** «Продолжить» после удержания. */
    public fun onResumeFromHold() {
        calls.perform(CallControl.ResumeFromHold)
    }

    /** Выбран пункт меню «Звук». */
    public fun onSelectRoute(route: CallRoute) {
        calls.perform(CallControl.SelectRoute(route))
    }

    /** «Перезвонить» по той же ссылке. */
    public fun onRecall() {
        viewModelScope.launch { calls.recall() }
    }

    /** «Заблокировать на 24 часа» гостя по ссылке. */
    public fun onBlockGuest() {
        // Номер звонка, чей гость заблокирован.
        val serial = calls.state.value.serial
        viewModelScope.launch { if (calls.blockGuest()) blockedGuestSerial.update { serial } }
    }

    /** «Закрыть» экран конца звонка. */
    public fun onClose() {
        calls.dismissEnded()
    }

    /** Состояние экрана по состоянию звонка [call], меткам [labels], фото, блоку гостя и времени [now]. */
    private fun stateOf(
        call: CallState,
        labels: Map<String, String>,
        contactPhoto: AvatarPhoto?,
        blockedGuest: Int?,
        now: Long,
    ): CallUiState {
        // Стадия экрана по фазе движка.
        val stage = stageOf(call)
        // Метка контакта, если пользователь его записал.
        val label = call.peerContactId?.let(labels::get)
        // Звонок по ссылке (исходящий).
        val linkCall = call.role == CallRole.CALLER && call.request?.target is CallTarget.Link
        // Идёт разговор (в том числе при восстановлении связи).
        val live = stage == CallStage.ACTIVE || stage == CallStage.RECONNECTING
        return CallUiState(
            isIdle = call.phase == CallPhase.Idle,
            stage = stage,
            name = nameOfPeer(call, label),
            initials = if (call.peerContactId != null) initialsOf(label) else "",
            photo = contactPhoto,
            status = statusOf(call, stage),
            elapsed = if (live) call.elapsedSeconds(now)?.let(::formatDuration) else null,
            linkUrl = if (linkCall) call.linkUrl else null,
            shareText = if (linkCall) call.linkUrl?.let { UiText.Res(R.string.invite_share_callText, it) } else null,
            isMuted = call.isMuted,
            isOnHold = call.isOnHold && live,
            route = call.route,
            hasHeadset = call.hasHeadset,
            reconnecting = stage == CallStage.RECONNECTING,
            warning = call.warning?.takeIf { live }?.let { UiText.Res(R.string.call_warning_endsSoon) },
            video = videoOf(call.video),
        ).withEnd(call, linkCall, blockedGuest)
    }

    /** Видео звонка для экрана: состояние сервиса и его экраны. */
    private fun videoOf(video: CallVideoState): CallVideoUi {
        // Экраны видео живы, пока есть видеосессия.
        val surfaces = calls.videoSurfaces
        return CallVideoUi(
            available = video.available,
            unavailable = video.unavailable,
            cameraOn = video.cameraOn,
            peerCameraOn = video.peerCameraOn,
            hasPeerVideo = video.hasPeerVideo,
            cameraDenied = video.cameraDenied,
            failed = video.failed,
            remote = surfaces?.remote,
            local = surfaces?.local,
        )
    }

    /** Итог звонка: причина, длительность и кнопки конца. */
    private fun CallUiState.withEnd(call: CallState, linkCall: Boolean, blockedGuest: Int?): CallUiState {
        // Фаза конца с причиной.
        val ended = call.phase as? CallPhase.Ended ?: return this
        // Отказ звонка, если он был.
        val failure = call.failure
        // Отказ из-за микрофона.
        val needsMicrophone = failure == CallFailure.MicrophoneDenied
        // Пояснение причины конца или отказа.
        val reason = when {
            needsMicrophone && call.role != CallRole.CALLER -> UiText.Res(R.string.call_mic_deniedAnswer)
            failure != null -> failure.displayText()
            else -> ended.reason.displayText()
        }
        // Перезвонить может только звонящий и не при запрещённом микрофоне.
        val canRecall = call.role == CallRole.CALLER && call.request != null && !needsMicrophone
        // Перезвонить можно по той же ссылке.
        val recallByLink = linkCall && ended.reason.allowsRecallByLink && call.linkCode != null
        return copy(
            endReason = reason,
            duration = call.durationSeconds?.let { UiText.Res(R.string.call_ended_duration, formatDuration(it)) },
            needsMicrophoneSettings = needsMicrophone,
            recallTitle = recallTitle(canRecall, recallByLink),
            canBlockGuest = linkCall && call.answeredAtMillis != null && blockedGuest != call.serial,
        )
    }

    /** Подпись «Перезвонить»: по той же ссылке или обычная; `null` — перезванивать нельзя. */
    private fun recallTitle(canRecall: Boolean, byLink: Boolean): UiText? = when {
        !canRecall -> null
        byLink -> UiText.Res(R.string.call_ended_recallLink)
        else -> UiText.Res(R.string.call_ended_recall)
    }

    /** Стадия по фазе движка. */
    private fun stageOf(call: CallState): CallStage {
        // Звонок по ссылке (исходящий).
        val linkCall = call.role == CallRole.CALLER && call.request?.target is CallTarget.Link
        return when (call.phase) {
            CallPhase.Incoming -> CallStage.INCOMING
            CallPhase.Idle, CallPhase.Starting -> CallStage.CONNECTING
            CallPhase.Ringing -> when {
                linkCall && !call.peerConnected -> CallStage.WAITING_FOR_GUEST
                linkCall -> CallStage.CONNECTING
                else -> CallStage.RINGING
            }
            CallPhase.Active -> CallStage.ACTIVE
            CallPhase.Reconnecting -> CallStage.RECONNECTING
            is CallPhase.Ended -> CallStage.ENDED
        }
    }

    /** Имя собеседника. */
    private fun nameOfPeer(call: CallState, label: String?): UiText = when {
        call.isTest -> UiText.Res(R.string.communication_testContact_name)
        call.peerContactId != null -> nameOf(label)
        // Ответ по ссылке: звонит владелец ссылки — его имя из ссылки, а не «Гость по ссылке» (TF-3, 13.10 iOS).
        call.role == CallRole.CALLEE_BY_LINK -> call.linkCallerName?.let(UiText::Raw)
            ?: UiText.Res(R.string.call_incoming_unknownName)
        call.role == CallRole.CALLEE -> UiText.Res(R.string.call_incoming_unknownName)
        else -> UiText.Res(R.string.call_peer_guest)
    }

    /** Строка под именем, пока таймера нет. */
    private fun statusOf(call: CallState, stage: CallStage): UiText? {
        // Идёт разговор (в том числе при восстановлении связи).
        val live = stage == CallStage.ACTIVE || stage == CallStage.RECONNECTING
        // Ресурс строки или `null` — нечего показывать.
        val id = when {
            call.isOnHold && live -> R.string.call_state_onHold
            stage == CallStage.INCOMING -> R.string.call_incoming_plain
            stage == CallStage.CONNECTING -> R.string.call_state_connecting
            stage == CallStage.WAITING_FOR_GUEST -> R.string.call_waiting_title
            stage == CallStage.RINGING -> R.string.call_state_ringing
            stage == CallStage.RECONNECTING -> R.string.call_state_reconnecting
            stage == CallStage.ACTIVE -> activeStatusId(call)
            else -> R.string.call_ended_title
        }
        return id?.let { UiText.Res(it) }
    }

    /** Строка под именем в разговоре без таймера: собеседник на удержании или видео подключается; иначе `null`. */
    private fun activeStatusId(call: CallState): Int? = when {
        call.peerOnHold -> R.string.call_state_peerOnHold
        call.video.peerCameraOn && !call.video.hasPeerVideo -> R.string.call_video_connecting
        else -> null
    }

    /** Значения экрана. */
    private companion object {
        /** Таймер обновляется раз в секунду. */
        const val TICK_MILLIS = 1_000L

        /** Сколько держать подписку после ухода с экрана. */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
