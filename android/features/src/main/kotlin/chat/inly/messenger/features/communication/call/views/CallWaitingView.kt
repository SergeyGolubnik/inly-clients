/*
 * CallWaitingView.kt
 * Inly Android · Общение · Звонок · Вид
 *
 * Что делает: стадия «ждём собеседника по ссылке»: подсказка, QR-код ссылки, «Отправить ссылку ещё раз» и «Отменить».
 * Зачем: ссылка-звонок живёт, пока гость её не откроет; QR — для того, кто рядом, «Отправить ещё раз» — для
 * мессенджера.
 * Связи: рисует CallScreen; кит — InlyQrCode, InlyPrimaryButton, InlyQuietButton.
 */

package chat.inly.messenger.features.communication.call.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyProgressIndicator
import chat.inly.messenger.designsystem.components.content.InlyQrCode
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Ожидание гостя по ссылке; [link] — `null`, пока ссылка создаётся. */
@Composable
internal fun CallWaitingView(
    link: String?,
    onShareAgain: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xxl),
    ) {
        InlyHintText(text = stringResource(R.string.call_waiting_subtitle), textAlign = TextAlign.Center)
        if (link != null) {
            InlyQrCode(text = link, contentDescription = stringResource(R.string.call_waiting_qrLabel))
        } else {
            InlyProgressIndicator(modifier = Modifier.size(InlySize.icon))
        }
        InlyPrimaryButton(
            title = stringResource(R.string.call_waiting_shareAgain),
            onClick = onShareAgain,
            icon = InlyIcon.SHARE,
            enabled = link != null,
        )
        InlyQuietButton(title = stringResource(R.string.common_action_cancel), onClick = onCancel)
    }
}

@InlyPreviews
@Composable
private fun CallWaitingViewPreview() {
    InlyPreviewSurface {
        CallWaitingView(link = "https://inly.chat/c/7K2M9QXA", onShareAgain = {}, onCancel = {})
    }
}
