/*
 * CallSetupScreen.kt
 * Inly Android · Общение · Набор звонка · Экран
 *
 * Что делает: экран «Звонок: имя» / «Звонок по ссылке» — вопрос имени для ссылки, галочка «Показывать имя», главная
 * кнопка и кнопка «Видеозвонок».
 * Зачем: второе касание из трёх до звонка (план «Общение», §5 сценарий 2); экран звонка открывается сам, этот экран
 * закрывается. Разрешение на микрофон просится в момент начала звонка.
 * Связи: CallSetupViewModel, CallSetupForm, rememberMicrophoneGate; открывают карточка контакта и вкладка «Чаты».
 * Аналог на iOS — CallSetupSheet.
 */

package chat.inly.messenger.features.communication.callsetup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlySecondaryButton
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.call.rememberMicrophoneGate
import chat.inly.messenger.features.communication.callsetup.views.CallSetupNameField
import chat.inly.messenger.features.communication.callsetup.views.CallSetupPreviewName
import chat.inly.messenger.features.communication.preview.CallPreviewData
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData

/** Экран набора; [onClose] закрывает его. */
@Composable
public fun CallSetupScreen(
    viewModel: CallSetupViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Состояние экрана; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Звонок начат: экран звонка откроется сам, этот закрывается.
    LaunchedEffect(state.isStarted) { if (state.isStarted) onClose() }
    // Ворота микрофона: звонок просит разрешение в момент нужды.
    val microphone = rememberMicrophoneGate()
    CallSetupContent(
        state = state,
        onNameChange = viewModel::onNameChange,
        onShowName = viewModel::onShowName,
        onStart = { microphone { viewModel.onStart() } },
        onStartVideo = { microphone { viewModel.onStartVideo() } },
        onClose = onClose,
        modifier = modifier,
    )
}

/** Экран набора без ViewModel: состояние [state] и лямбды намерений; превьюится отдельно. */
@Composable
internal fun CallSetupContent(
    state: CallSetupUiState,
    onNameChange: (String) -> Unit,
    onShowName: (Boolean) -> Unit,
    onStart: () -> Unit,
    onStartVideo: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlySheetScaffold(
        title = state.title.resolve(),
        modifier = modifier,
        closeTitle = stringResource(R.string.common_action_cancel),
        onClose = onClose,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.l)) {
            if (state.asksName) CallSetupNameField(name = state.name, onNameChange = onNameChange)
            if (state.isLink) CallSetupPreviewName(showsName = state.showsName, onShowName = onShowName)
            InlyPrimaryButton(title = state.primaryTitle.resolve(), onClick = onStart, size = InlyButtonSize.WIDE)
            if (state.showsVideoCall) {
                InlySecondaryButton(
                    title = stringResource(R.string.call_setup_videoCall),
                    onClick = onStartVideo,
                    modifier = Modifier.fillMaxWidth(),
                    icon = InlyIcon.VIDEO,
                    fullWidth = true,
                )
            }
            if (state.videoUnavailable) InlyHintText(text = stringResource(R.string.call_video_unavailableAndroid))
        }
    }
}

@InlyPreviews
@Composable
private fun CallSetupScreenWithViewModelPreview() {
    InlyTheme {
        CallSetupScreen(
            viewModel = viewModel { CommunicationPreviewData.callSetupViewModel() },
            onClose = {},
        )
    }
}

@InlyPreviews
@Composable
private fun CallSetupScreenPreview() {
    InlyTheme {
        CallSetupContent(
            state = CallPreviewData.setupVideo,
            onNameChange = {},
            onShowName = {},
            onStart = {},
            onStartVideo = {},
            onClose = {},
        )
    }
}

@InlyPreviews
@Composable
private fun CallSetupNoVideoPreview() {
    InlyTheme {
        CallSetupContent(
            state = CallPreviewData.setupNoVideo,
            onNameChange = {},
            onShowName = {},
            onStart = {},
            onStartVideo = {},
            onClose = {},
        )
    }
}

@InlyPreviews
@Composable
private fun CallSetupLinkPreview() {
    InlyTheme {
        CallSetupContent(
            state = CallPreviewData.setupLink,
            onNameChange = {},
            onShowName = {},
            onStart = {},
            onStartVideo = {},
            onClose = {},
        )
    }
}
