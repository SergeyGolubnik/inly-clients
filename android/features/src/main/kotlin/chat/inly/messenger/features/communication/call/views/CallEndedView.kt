/*
 * CallEndedView.kt
 * Inly Android · Общение · Звонок · Вид
 *
 * Что делает: стадия «звонок завершён»: причина или отказ своими словами, длительность, «Открыть настройки»
 * (микрофон), «Позвонить без перевода» (баланс), «Перезвонить» (по ссылке — «по той же ссылке»), «Заблокировать на 24
 * часа» гостя и «Закрыть».
 * Зачем: ERR-0214/0263 iOS — каждый отказ называет причину и подсказывает действие; длительность считается по отметке
 * конца и не растёт (ERR-0217).
 * Связи: рисует CallScreen; кит — InlyPrimaryButton, InlyQuietButton, InlyText, InlyHintText.
 */

package chat.inly.messenger.features.communication.call.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.call.CallUiState
import chat.inly.messenger.features.communication.preview.CallPreviewData

/** Итог звонка и кнопки конца. */
@Composable
internal fun CallEndedView(
    state: CallUiState,
    onOpenSettings: () -> Unit,
    onRecall: () -> Unit,
    onBlockGuest: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(InlySpacing.m),
    ) {
        state.endReason?.let { reason ->
            InlyText(
                text = reason.resolve(),
                modifier = Modifier.fillMaxWidth(),
                style = InlyTheme.typography.callout,
                textAlign = TextAlign.Center,
            )
        }
        state.duration?.let { InlyHintText(text = it.resolve(), textAlign = TextAlign.Center) }
        if (state.needsMicrophoneSettings) {
            InlyPrimaryButton(title = stringResource(R.string.call_mic_openSettings), onClick = onOpenSettings)
        }
        state.recallTitle?.let { title ->
            InlyPrimaryButton(title = title.resolve(), onClick = onRecall, icon = InlyIcon.CALL)
        }
        if (state.canBlockGuest) {
            InlyQuietButton(title = stringResource(R.string.call_ended_blockGuest), onClick = onBlockGuest)
        }
        InlyQuietButton(title = stringResource(R.string.common_action_close), onClick = onClose)
    }
}

@InlyPreviews
@Composable
private fun CallEndedViewPreview() {
    InlyPreviewSurface {
        CallEndedView(
            state = CallPreviewData.ended,
            onOpenSettings = {},
            onRecall = {},
            onBlockGuest = {},
            onClose = {},
        )
    }
}
