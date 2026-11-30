/*
 * InlyCallControlBar.kt
 * Inly Android · Кит «Sova» · Компоненты · Звонок
 *
 * Что делает: ряд кнопок панели звонка по центру с равными промежутками.
 * Зачем: кнопки входящего («Отклонить», «Ответить») и разговора («Звук выкл.», «Звук», «Завершить») стоят одинаково.
 * Связи: содержит InlyCallControlButton и InlyAudioRouteButton.
 */

package chat.inly.messenger.designsystem.components.call

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Панель кнопок звонка. */
@Composable
public fun InlyCallControlBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.screen, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Top,
        content = content,
    )
}

@InlyPreviews
@Composable
private fun InlyCallControlBarPreview() {
    InlyPreviewSurface {
        InlyCallControlBar {
            InlyCallControlButton(
                icon = InlyIcon.CALL_END,
                title = stringResource(R.string.call_incoming_decline),
                onClick = {},
                style = InlyCallControlStyle.END,
            )
            InlyCallControlButton(
                icon = InlyIcon.CALL,
                title = stringResource(R.string.call_incoming_answer),
                onClick = {},
                style = InlyCallControlStyle.ON,
            )
        }
    }
}
