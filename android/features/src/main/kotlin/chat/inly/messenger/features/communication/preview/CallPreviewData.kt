/*
 * CallPreviewData.kt
 * Inly Android · Общение · Превью
 *
 * Что делает: готовые состояния экрана звонка и ViewModel без сети, звука и системы для превью: входящий, вызов,
 * ожидание гостя по ссылке, разговор, конец.
 * Зачем: превью не ходят в сеть и не трогают микрофон (conventions §11, ERR-0012).
 * Связи: пользуются превью в :features/communication/call; общение — CommunicationPreviewData.
 */

package chat.inly.messenger.features.communication.preview

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.features.communication.call.CallStage
import chat.inly.messenger.features.communication.call.CallUiState
import chat.inly.messenger.features.communication.call.CallVideoUi
import chat.inly.messenger.features.communication.call.CallViewModel
import chat.inly.messenger.features.communication.callsetup.CallSetupUiState
import chat.inly.messenger.models.call.CallIncoming
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.services.call.CallControl
import chat.inly.messenger.services.call.CallRoute
import chat.inly.messenger.services.call.CallService
import chat.inly.messenger.services.call.CallState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Состояния и ViewModel экрана звонка для превью. */
internal object CallPreviewData {
    /** Имя образца: метка контакта «Anna». */
    private const val ANNA = "Anna"

    /** Цвет кадра собеседника в превью. */
    private const val PEER_COLOR = 0xFF2F5D7C.toInt()

    /** Цвет своего кадра в превью. */
    private const val OWN_COLOR = 0xFF7C4F2F.toInt()

    /** Имя «Anna» образца. */
    private val NAME_ANNA = UiText.Raw(ANNA)

    /** Ссылка-звонок образца. */
    private const val LINK = "https://inly.chat/c/7K2M9QXA"

    /** Предупреждение образца: резерв кончается. */
    val warning: UiText = UiText.Res(R.string.call_warning_balance)

    /** Экран набора: контакт «Anna». */
    val setupVideo: CallSetupUiState = CallSetupUiState(
        title = UiText.Res(R.string.call_setup_titleContact, NAME_ANNA),
        myLanguage = "ru",
        showsVideoCall = true,
    )

    /** Экран набора: видео невозможно на этом телефоне. */
    val setupNoVideo: CallSetupUiState = setupVideo.copy(showsVideoCall = false, videoUnavailable = true)

    /** Экран набора по ссылке: имя ещё не задано. */
    val setupLink: CallSetupUiState = CallSetupUiState(
        isLink = true,
        title = UiText.Res(R.string.call_setup_titleLink),
        asksName = true,
        primaryTitle = UiText.Res(R.string.call_setup_sendLink),
    )

    /** Входящий звонит. */
    val incoming: CallUiState = CallUiState(
        isIdle = false,
        stage = CallStage.INCOMING,
        name = NAME_ANNA,
        initials = "A",
        status = UiText.Res(R.string.call_incoming_plain),
    )

    /** Вызываем контакта. */
    val ringing: CallUiState = incoming.copy(
        stage = CallStage.RINGING,
        status = UiText.Res(R.string.call_state_ringing),
    )

    /** Ждём гостя по ссылке. */
    val waiting: CallUiState = CallUiState(
        isIdle = false,
        stage = CallStage.WAITING_FOR_GUEST,
        name = UiText.Res(R.string.call_peer_guest),
        status = UiText.Res(R.string.call_waiting_title),
        linkUrl = LINK,
        shareText = UiText.Res(R.string.invite_share_callText, LINK),
    )

    /** Разговор: таймер, звук у уха. */
    val active: CallUiState = CallUiState(
        isIdle = false,
        stage = CallStage.ACTIVE,
        name = NAME_ANNA,
        initials = "A",
        elapsed = "3:05",
        route = CallRoute.EARPIECE,
    )

    /** Видеозвонок: видно собеседника, своя камера в углу. */
    val activeVideo: CallUiState = active.copy(
        video = CallVideoUi(
            available = true,
            cameraOn = true,
            peerCameraOn = true,
            hasPeerVideo = true,
            remote = PreviewVideoSurface(PEER_COLOR),
            local = PreviewVideoSurface(OWN_COLOR),
        ),
    )

    /** Видеозвонок: камера запрещена, видео недоступно — плашки. */
    val videoBanners: CallUiState = active.copy(
        video = CallVideoUi(available = true, cameraDenied = true, unavailable = true, failed = true),
    )

    /** Конец: собеседник не ответил. */
    val ended: CallUiState = CallUiState(
        isIdle = false,
        stage = CallStage.ENDED,
        name = NAME_ANNA,
        initials = "A",
        status = UiText.Res(R.string.call_ended_title),
        endReason = UiText.Res(R.string.call_ended_noAnswer),
        duration = UiText.Res(R.string.call_ended_duration, "0:42"),
        recallTitle = UiText.Res(R.string.call_ended_recall),
    )

    /** ViewModel экрана звонка на заглушках: идёт разговор. */
    fun viewModel(): CallViewModel = CallViewModel(
        calls = calls,
        communication = CommunicationPreviewData.service,
        preferences = CommunicationPreviewData.preferences,
        avatars = CommunicationPreviewData.avatars,
        clock = object : Clock {
            override fun nowNanos(): Long = 0L
        },
    )

    /** Звонки без сети: идёт разговор с контактом c1. */
    val calls: CallService = object : CallService {
        override val state: StateFlow<CallState> =
            MutableStateFlow(CallState(phase = CallPhase.Active, peerContactId = "c1", answeredAtMillis = 0L))

        override suspend fun call(request: CallRequest) = Unit

        override suspend fun receiveIncoming(incoming: CallIncoming) = Unit

        override suspend fun answerIncoming(): Boolean = true

        override suspend fun answerByLink(callId: String, peerName: String?) = Unit

        override fun hangUp() = Unit

        override fun perform(control: CallControl) = Unit

        override suspend fun recall() = Unit

        override fun dismissEnded() = Unit

        override suspend fun blockGuest(): Boolean = true
    }
}
