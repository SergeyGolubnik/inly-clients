/*
 * CallActiveView.kt
 * Inly Android · Общение · Звонок · Вид
 *
 * Что делает: стадия «идёт разговор»: плашки («Связь восстанавливается», «Звонок на удержании» с «Продолжить»,
 * «Звонок без перевода», предупреждение сервера) и панель — «Звук выкл.», «Звук» (меню «Телефон / Динамик /
 * Гарнитура»), «Завершить».
 * Зачем: на панели ровно то, что нужно в разговоре: микрофон, звук, «Видео» (когда видео возможно) и
 * «Завершить»; плашки про видео — «камера запрещена», «видео недоступно», «видео не соединилось».
 * Связи: рисует CallScreen; кит — InlyCallStatusBanner, InlyCallControlBar, InlyCallControlButton,
 * InlyAudioRouteButton.
 */

package chat.inly.messenger.features.communication.call.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.call.InlyAudioRouteButton
import chat.inly.messenger.designsystem.components.call.InlyCallControlBar
import chat.inly.messenger.designsystem.components.call.InlyCallControlButton
import chat.inly.messenger.designsystem.components.call.InlyCallControlStyle
import chat.inly.messenger.designsystem.components.call.InlyCallStatusBanner
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTone
import chat.inly.messenger.features.communication.call.CallUiState
import chat.inly.messenger.features.communication.preview.CallPreviewData
import chat.inly.messenger.services.call.CallRoute
import kotlinx.collections.immutable.toImmutableList

/** Плашки и панель разговора. */
@Composable
internal fun CallActiveView(
    state: CallUiState,
    onToggleMute: () -> Unit,
    onSelectRoute: (CallRoute) -> Unit,
    onResumeFromHold: () -> Unit,
    onHangUp: () -> Unit,
    onToggleCamera: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(InlySpacing.m)) {
        if (state.reconnecting) {
            InlyCallStatusBanner(
                icon = InlyIcon.PHASE_CONNECTING,
                message = stringResource(R.string.call_state_reconnecting),
                tone = InlyTone.WARNING,
            )
        }
        if (state.isOnHold) {
            InlyCallStatusBanner(
                icon = InlyIcon.CALL_ON_HOLD,
                message = stringResource(R.string.call_state_onHold),
                tone = InlyTone.WARNING,
                actionTitle = stringResource(R.string.call_holdResume),
                onAction = onResumeFromHold,
            )
        }
        state.warning?.let { warning ->
            InlyCallStatusBanner(icon = InlyIcon.LOW_BALANCE, message = warning.resolve(), tone = InlyTone.WARNING)
        }
        VideoBanners(state, onOpenSettings)
        // Видео на весь экран: плашки остаются сверху, панель прижата к низу.
        if (state.video.showsRemote) Spacer(modifier = Modifier.weight(1f))
        CallPanel(state, onToggleMute, onToggleCamera, onSelectRoute, onHangUp)
    }
}

/** Плашки про видео: камера запрещена, видео недоступно здесь, видео не соединилось. */
@Composable
private fun VideoBanners(state: CallUiState, onOpenSettings: () -> Unit) {
    if (state.video.cameraDenied) {
        InlyCallStatusBanner(
            icon = InlyIcon.VIDEO,
            message = stringResource(R.string.call_video_cameraDenied),
            tone = InlyTone.WARNING,
            actionTitle = stringResource(R.string.call_video_openSettings),
            onAction = onOpenSettings,
        )
    }
    if (state.video.unavailable) {
        InlyCallStatusBanner(
            icon = InlyIcon.VIDEO,
            message = stringResource(R.string.call_video_unavailableAndroid),
            tone = InlyTone.OTHER,
        )
    }
    if (state.video.failed) {
        InlyCallStatusBanner(
            icon = InlyIcon.VIDEO,
            message = stringResource(R.string.web_call_videoFailed),
            tone = InlyTone.WARNING,
        )
    }
}

/** Панель: «Звук выкл.», «Звук», «Завершить». */
@Composable
private fun CallPanel(
    state: CallUiState,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onSelectRoute: (CallRoute) -> Unit,
    onHangUp: () -> Unit,
) {
    // Пункты меню «Звук» с отметкой настоящего маршрута.
    val items = state.routes.map { route ->
        InlyMenuItem(title = route.title(), onClick = { onSelectRoute(route) }, checked = route == state.route)
    }.toImmutableList()
    InlyCallControlBar {
        InlyCallControlButton(
            icon = InlyIcon.MIC_OFF,
            title = stringResource(R.string.call_control_mute),
            onClick = onToggleMute,
            style = if (state.isMuted) InlyCallControlStyle.ON else InlyCallControlStyle.NORMAL,
        )
        if (state.video.available) {
            InlyCallControlButton(
                icon = InlyIcon.VIDEO,
                title = stringResource(R.string.call_control_video),
                onClick = onToggleCamera,
                style = if (state.video.cameraOn) InlyCallControlStyle.ON else InlyCallControlStyle.NORMAL,
            )
        }
        InlyAudioRouteButton(
            icon = state.route.icon(),
            title = stringResource(R.string.call_control_audio),
            items = items,
        )
        InlyCallControlButton(
            icon = InlyIcon.CALL_END,
            title = stringResource(R.string.call_control_end),
            onClick = onHangUp,
            style = InlyCallControlStyle.END,
        )
    }
}

/** Подпись пункта меню «Звук». */
@Composable
private fun CallRoute.title(): String = stringResource(
    when (this) {
        CallRoute.EARPIECE -> R.string.call_route_phone
        CallRoute.SPEAKER -> R.string.call_route_speaker
        CallRoute.HEADSET -> R.string.call_route_wired
    },
)

/** Иконка кнопки «Звук» по настоящему маршруту; пока звук не пошёл — «у уха». */
private fun CallRoute?.icon(): InlyIcon = when (this) {
    CallRoute.SPEAKER -> InlyIcon.SPEAKER
    CallRoute.HEADSET -> InlyIcon.HEADSET
    CallRoute.EARPIECE, null -> InlyIcon.EARPIECE
}

@InlyPreviews
@Composable
private fun CallActiveViewPreview() {
    InlyPreviewSurface {
        CallActiveView(
            state = CallPreviewData.active.copy(
                isOnHold = true,
                reconnecting = true,
                warning = CallPreviewData.warning,
            ),
            onToggleMute = {},
            onSelectRoute = {},
            onResumeFromHold = {},
            onHangUp = {},
            onToggleCamera = {},
            onOpenSettings = {},
        )
    }
}
