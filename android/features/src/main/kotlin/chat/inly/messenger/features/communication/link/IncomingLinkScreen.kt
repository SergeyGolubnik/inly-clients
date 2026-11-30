/*
 * IncomingLinkScreen.kt
 * Inly Android · Общение · Ссылка · Экран
 *
 * Что делает: экран открытой ссылки: приглашение — «Анна приглашает вас в контакты Inly» с кнопками «Добавить в
 * контакты» и «Не сейчас»; звонок — «Анна звонит вам через Сову» с кнопками «Ответить» и «Отклонить»; отказ — текст
 * причины; после добавления — «Как записать?».
 * Зачем: ссылка из браузера или мессенджера (App Links `https://inly.chat/c/<код>`, запасная `inly://c/<код>`)
 * добавляет контакт одним касанием.
 * Связи: IncomingLinkViewModel; кит — InlySheetScaffold, InlyPrimaryButton, InlyQuietButton, InlyInputDialog;
 * открывает AppRoot.
 */

package chat.inly.messenger.features.communication.link

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyAvatar
import chat.inly.messenger.designsystem.components.content.InlyInputDialog
import chat.inly.messenger.designsystem.components.content.InlyProgressIndicator
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.call.rememberMicrophoneGate
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData

/** Экран открытой ссылки; [onClose] закрывает его. */
@Composable
public fun IncomingLinkScreen(viewModel: IncomingLinkViewModel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    // Состояние экрана; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.onAppear() }
    LaunchedEffect(state.isFinished) { if (state.isFinished) onClose() }
    // Ворота микрофона: ответ на звонок просит разрешение в момент нужды.
    val microphone = rememberMicrophoneGate()
    IncomingLinkContent(
        state = state,
        onAdd = viewModel::onAdd,
        onAnswer = { microphone { viewModel.onAnswer() } },
        onDecline = viewModel::onDecline,
        onDismiss = viewModel::onDismiss,
        onNameSaved = viewModel::onNameSaved,
        onNameSkipped = viewModel::onNameSkipped,
        modifier = modifier,
    )
}

/** Экран ссылки без ViewModel: состояние [state] и лямбды намерений; превьюится отдельно. */
@Composable
internal fun IncomingLinkContent(
    state: IncomingLinkUiState,
    onAdd: () -> Unit,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onDismiss: () -> Unit,
    onNameSaved: (String) -> Unit,
    onNameSkipped: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlySheetScaffold(
        title = stringResource(R.string.invite_title),
        modifier = modifier,
        closeTitle = stringResource(R.string.common_action_close),
        onClose = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(InlySpacing.l),
        ) {
            InlyAvatar(initials = "", size = InlySize.avatarLarge)
            LinkStage(state = state, onAdd = onAdd, onAnswer = onAnswer, onDecline = onDecline, onDismiss = onDismiss)
        }
    }
    state.namePrompt?.let { prompt ->
        InlyInputDialog(
            title = stringResource(R.string.contact_name_title),
            footnote = stringResource(R.string.contact_name_footnote),
            placeholder = stringResource(R.string.invite_name_prompt),
            initial = prompt.suggestion,
            confirmTitle = stringResource(R.string.contact_name_save),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = onNameSaved,
            onDismiss = onNameSkipped,
        )
    }
}

/** Содержимое ссылки по стадии: проверка, приглашение, звонок или отказ. */
@Composable
private fun LinkStage(
    state: IncomingLinkUiState,
    onAdd: () -> Unit,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onDismiss: () -> Unit,
) {
    when (state.stage) {
        IncomingLinkStage.LOADING -> {
            InlyProgressIndicator()
            InlyHintText(text = state.title.resolve(), textAlign = TextAlign.Center)
        }
        IncomingLinkStage.CONTACT -> {
            InlyText(text = state.title.resolve(), textAlign = TextAlign.Center)
            InlyPrimaryButton(
                title = stringResource(R.string.incoming_contact_add),
                onClick = onAdd,
                size = InlyButtonSize.WIDE,
                enabled = !state.isBusy,
            )
            InlyQuietButton(
                title = stringResource(R.string.common_action_cancel),
                onClick = onDismiss,
                fullWidth = true,
            )
        }
        IncomingLinkStage.CALL -> {
            InlyText(text = state.title.resolve(), textAlign = TextAlign.Center)
            InlyPrimaryButton(
                title = stringResource(R.string.incoming_call_answer),
                onClick = onAnswer,
                icon = InlyIcon.CALL,
                size = InlyButtonSize.WIDE,
            )
            InlyQuietButton(
                title = stringResource(R.string.incoming_call_decline),
                onClick = onDecline,
                fullWidth = true,
            )
        }
        IncomingLinkStage.FAILED ->
            InlyHintText(text = state.failure?.resolve().orEmpty(), textAlign = TextAlign.Center)
    }
}

@InlyPreviews
@Composable
private fun IncomingLinkScreenPreview() {
    InlyTheme {
        IncomingLinkScreen(viewModel = viewModel { CommunicationPreviewData.linkViewModel() }, onClose = {})
    }
}

@InlyPreviews
@Composable
private fun IncomingLinkCallPreview() {
    InlyTheme {
        IncomingLinkContent(
            state = CommunicationPreviewData.linkCall,
            onAdd = {},
            onAnswer = {},
            onDecline = {},
            onDismiss = {},
            onNameSaved = {},
            onNameSkipped = {},
        )
    }
}

@InlyPreviews
@Composable
private fun IncomingLinkContentPreview() {
    InlyTheme {
        IncomingLinkContent(
            state = CommunicationPreviewData.link,
            onAdd = {},
            onAnswer = {},
            onDecline = {},
            onDismiss = {},
            onNameSaved = {},
            onNameSkipped = {},
        )
    }
}
