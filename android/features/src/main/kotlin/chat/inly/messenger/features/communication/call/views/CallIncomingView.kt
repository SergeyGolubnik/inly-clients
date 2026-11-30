/*
 * CallIncomingView.kt
 * Inly Android · Общение · Звонок · Вид
 *
 * Что делает: стадия «входящий звонит»: подпись «Вам звонят через Сову» и две кнопки — «Отклонить» и «Ответить».
 * Зачем: экран ответа в приложении и на заблокированном телефоне (Activity поверх экрана блокировки); отвечать
 * бесплатно.
 * Связи: рисует CallScreen; кит — InlyCallControlBar, InlyCallControlButton.
 */

package chat.inly.messenger.features.communication.call.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.call.InlyCallControlBar
import chat.inly.messenger.designsystem.components.call.InlyCallControlButton
import chat.inly.messenger.designsystem.components.call.InlyCallControlStyle
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Кнопки входящего звонка. */
@Composable
internal fun CallIncomingView(onAnswer: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xxl),
    ) {
        InlyCallControlBar {
            InlyCallControlButton(
                icon = InlyIcon.CALL_END,
                title = stringResource(R.string.call_incoming_decline),
                onClick = onDecline,
                style = InlyCallControlStyle.END,
            )
            InlyCallControlButton(
                icon = InlyIcon.CALL,
                title = stringResource(R.string.call_incoming_answer),
                onClick = onAnswer,
                style = InlyCallControlStyle.ON,
            )
        }
    }
}

@InlyPreviews
@Composable
private fun CallIncomingViewPreview() {
    InlyPreviewSurface {
        CallIncomingView(onAnswer = {}, onDecline = {})
    }
}
