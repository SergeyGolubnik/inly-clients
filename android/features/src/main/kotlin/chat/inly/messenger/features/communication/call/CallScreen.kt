/*
 * CallScreen.kt
 * Inly Android · Общение · Звонок · Экран
 *
 * Что делает: экран звонка — шапка собеседника и содержимое стадии: входящий (ответить / отклонить), соединение,
 * ожидание гостя по ссылке с QR, вызов, разговор с панелью, конец звонка. Ссылка-звонок сама открывает «Поделиться»
 * один раз.
 * Видеозвонок: видео собеседника на весь экран под шапкой и панелью, своя камера — плиткой в углу с «Сменить камеру»;
 * камера в фоне выключается, звонок идёт; разрешение камеры спрашивается при нажатии «Видео» и при звонке «Видео».
 * Зачем: один экран для всех видов звонка; живёт в отдельном окне (CallActivity), а не слоем внутри навигации, чтобы
 * «Завершить» всегда было видно и работало поверх экрана блокировки (ERR-0206 iOS). Когда звонка нет, окно
 * закрывается.
 * Связи: CallViewModel, каталог views; ворота микрофона — CallMicrophone; «Поделиться» — presentation/ShareLink.
 * Аналог на iOS — CallScreen.swift.
 */

package chat.inly.messenger.features.communication.call

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.call.InlyCallControlBar
import chat.inly.messenger.designsystem.components.call.InlyCallControlButton
import chat.inly.messenger.designsystem.components.call.InlyCallControlStyle
import chat.inly.messenger.designsystem.components.call.InlyVideoSurface
import chat.inly.messenger.designsystem.components.call.InlyVideoTile
import chat.inly.messenger.designsystem.components.content.InlyProgressIndicator
import chat.inly.messenger.designsystem.components.layout.inlyReadableWidth
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.call.views.CallActiveView
import chat.inly.messenger.features.communication.call.views.CallEndedView
import chat.inly.messenger.features.communication.call.views.CallHeader
import chat.inly.messenger.features.communication.call.views.CallIncomingView
import chat.inly.messenger.features.communication.call.views.CallWaitingView
import chat.inly.messenger.features.communication.presentation.openApplicationSettings
import chat.inly.messenger.features.communication.presentation.shareLinkText
import chat.inly.messenger.features.communication.preview.CallPreviewData

/** Экран звонка; [onClose] зовётся, когда звонка нет: окно пора закрыть. */
@Composable
public fun CallScreen(viewModel: CallViewModel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    // Состояние экрана; сбор останавливается, когда окно не видно.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val microphone = rememberMicrophoneGate()
    // Ворота камеры: просьба разрешения и включение.
    val camera = rememberCameraGate()
    // Камеру при звонке «Видео» просим один раз: движок включил её сразу и получил отказ — разрешения ещё нет.
    var askedCamera by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onForeground(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onForeground(true) }
    LaunchedEffect(state.video.cameraDenied) {
        if (state.video.cameraDenied && !askedCamera && !hasCamera(context)) {
            askedCamera = true
            camera(viewModel::onToggleCamera, {})
        }
    }
    // Текст «Поделиться» и ссылка, которую «Поделиться» уже открывал сам: на одну ссылку — один раз.
    val shareText = state.shareText?.resolve()
    var autoShared by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(state.isIdle) { if (state.isIdle) onClose() }
    LaunchedEffect(state.linkUrl, shareText) {
        // Ссылка-звонок, если она уже есть.
        val url = state.linkUrl
        if (url != null && shareText != null && autoShared != url) {
            autoShared = url
            shareLinkText(context, shareText)
        }
    }
    CallContent(
        state = state,
        onAnswer = { microphone { viewModel.onAnswer() } },
        onHangUp = viewModel::onHangUp,
        onToggleMute = viewModel::onToggleMute,
        onSelectRoute = viewModel::onSelectRoute,
        onResumeFromHold = viewModel::onResumeFromHold,
        onShareAgain = { shareText?.let { shareLinkText(context, it) } },
        onOpenSettings = { openApplicationSettings(context) },
        onRecall = { microphone { viewModel.onRecall() } },
        onBlockGuest = viewModel::onBlockGuest,
        onClose = viewModel::onClose,
        onToggleCamera = {
            // Выключить можно сразу, включить — после разрешения; отказ — плашка «Открыть настройки».
            if (state.video.cameraOn) {
                viewModel.onToggleCamera()
            } else {
                camera(viewModel::onToggleCamera, viewModel::onCameraDenied)
            }
        },
        onSwitchCamera = viewModel::onSwitchCamera,
        modifier = modifier,
    )
}

/** Экран звонка без ViewModel: состояние [state] и лямбды намерений; превьюится отдельно. */
@Composable
@Suppress("LongParameterList") // одно намерение экрана — одна лямбда: так видно, что экран умеет
internal fun CallContent(
    state: CallUiState,
    onAnswer: () -> Unit,
    onHangUp: () -> Unit,
    onToggleMute: () -> Unit,
    onSelectRoute: (chat.inly.messenger.services.call.CallRoute) -> Unit,
    onResumeFromHold: () -> Unit,
    onShareAgain: () -> Unit,
    onOpenSettings: () -> Unit,
    onRecall: () -> Unit,
    onBlockGuest: () -> Unit,
    onClose: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Поверх видео собеседника — всегда тёмная тема: текст и панель читаются на любом кадре.
    InlyTheme(darkTheme = state.video.showsRemote || isSystemInDarkTheme()) {
        Box(modifier = modifier.fillMaxSize().background(InlyTheme.colors.screenBackground)) {
            // Видео собеседника — под всем остальным, на весь экран.
            state.video.remote?.takeIf { state.video.showsRemote }?.let { surface ->
                InlyVideoSurface(
                    createView = surface::createView,
                    releaseView = surface::releaseView,
                    modifier = Modifier.fillMaxSize(),
                    dimmed = true,
                )
            }
            CallLayer(state, onSwitchCamera) {
                CallHeader(state = state)
                StageContent(
                    state = state,
                    onAnswer = onAnswer,
                    onHangUp = onHangUp,
                    onToggleMute = onToggleMute,
                    onSelectRoute = onSelectRoute,
                    onResumeFromHold = onResumeFromHold,
                    onShareAgain = onShareAgain,
                    onOpenSettings = onOpenSettings,
                    onRecall = onRecall,
                    onBlockGuest = onBlockGuest,
                    onClose = onClose,
                    onToggleCamera = onToggleCamera,
                )
            }
        }
    }
}

/** Слой экрана над видео: поля, колонка шапки и стадии, своя камера в углу. */
@Composable
private fun CallLayer(state: CallUiState, onSwitchCamera: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = InlySpacing.screenSide, vertical = InlySpacing.screenPadding)
            .inlyReadableWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(InlySpacing.xxl),
            content = content,
        )
        // Своя камера в углу: видна, пока разговор идёт.
        state.video.local?.takeIf { state.video.showsLocal }?.let { surface ->
            InlyVideoTile(
                createView = surface::createView,
                releaseView = surface::releaseView,
                flipTitle = stringResource(R.string.call_video_flipCamera),
                onFlip = onSwitchCamera,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}

/** Содержимое стадии под шапкой. */
@Composable
@Suppress("LongParameterList") // те же намерения, что у CallContent
private fun ColumnScope.StageContent(
    state: CallUiState,
    onAnswer: () -> Unit,
    onHangUp: () -> Unit,
    onToggleMute: () -> Unit,
    onSelectRoute: (chat.inly.messenger.services.call.CallRoute) -> Unit,
    onResumeFromHold: () -> Unit,
    onShareAgain: () -> Unit,
    onOpenSettings: () -> Unit,
    onRecall: () -> Unit,
    onBlockGuest: () -> Unit,
    onClose: () -> Unit,
    onToggleCamera: () -> Unit,
) {
    when (state.stage) {
        CallStage.INCOMING -> CallIncomingView(onAnswer = onAnswer, onDecline = onHangUp)
        CallStage.CONNECTING, CallStage.RINGING -> {
            InlyProgressIndicator()
            InlyCallControlBar {
                InlyCallControlButton(
                    icon = InlyIcon.CALL_END,
                    title = stringResource(R.string.call_control_end),
                    onClick = onHangUp,
                    style = InlyCallControlStyle.END,
                )
            }
        }
        CallStage.WAITING_FOR_GUEST ->
            CallWaitingView(link = state.linkUrl, onShareAgain = onShareAgain, onCancel = onHangUp)
        CallStage.ACTIVE, CallStage.RECONNECTING -> CallActiveView(
            state = state,
            onToggleMute = onToggleMute,
            onSelectRoute = onSelectRoute,
            onResumeFromHold = onResumeFromHold,
            onHangUp = onHangUp,
            onToggleCamera = onToggleCamera,
            onOpenSettings = onOpenSettings,
            modifier = Modifier.weight(1f),
        )
        CallStage.ENDED -> CallEndedView(
            state = state,
            onOpenSettings = onOpenSettings,
            onRecall = onRecall,
            onBlockGuest = onBlockGuest,
            onClose = onClose,
        )
    }
}

@InlyPreviews
@Composable
private fun CallScreenPreview() {
    InlyTheme {
        CallScreen(viewModel = viewModel { CallPreviewData.viewModel() }, onClose = {})
    }
}

@InlyPreviews
@Composable
private fun CallContentIncomingPreview() {
    InlyTheme { CallContent(CallPreviewData.incoming, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
}

@InlyPreviews
@Composable
private fun CallContentActivePreview() {
    InlyTheme { CallContent(CallPreviewData.active, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
}

@InlyPreviews
@Composable
private fun CallContentVideoPreview() {
    InlyTheme { CallContent(CallPreviewData.activeVideo, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
}

@InlyPreviews
@Composable
private fun CallContentVideoBannersPreview() {
    InlyTheme { CallContent(CallPreviewData.videoBanners, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
}

@InlyPreviews
@Composable
private fun CallContentWaitingPreview() {
    InlyTheme { CallContent(CallPreviewData.waiting, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
}

@InlyPreviews
@Composable
private fun CallContentEndedPreview() {
    InlyTheme { CallContent(CallPreviewData.ended, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
}
