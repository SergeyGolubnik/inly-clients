/*
 * InlyCallControlButton.kt
 * Inly Android · Кит «Sova» · Компоненты · Звонок
 *
 * Что делает: круглая кнопка панели звонка с подписью под ней: «Звук выкл.», «Динамик», «Завершить», «Ответить».
 * Зачем: одинаковые крупные кнопки для экранов входящего и разговора (как iOS `InlyCallControlButton`); подпись нужна
 * и глазам, и TalkBack, зона нажатия — весь круг (64 dp).
 * Связи: виды — InlyCallControlStyle, иконки — InlyIcon; панель — InlyCallControlBar; меню «Звук» —
 * InlyAudioRouteButton.
 */

package chat.inly.messenger.designsystem.components.call

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Круглая кнопка панели звонка с подписью. */
@Composable
public fun InlyCallControlButton(
    icon: InlyIcon,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: InlyCallControlStyle = InlyCallControlStyle.NORMAL,
) {
    // Палитра темы: заливка и цвет иконки по виду кнопки.
    val colors = InlyTheme.colors
    val fill = when (style) {
        InlyCallControlStyle.NORMAL -> colors.controlFill
        InlyCallControlStyle.ON -> colors.accent
        InlyCallControlStyle.END -> colors.error
    }
    val tint = when (style) {
        InlyCallControlStyle.NORMAL -> colors.textPrimary
        InlyCallControlStyle.ON -> colors.onAccent
        InlyCallControlStyle.END -> colors.onAccentDeep
    }
    Column(
        modifier = modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = title
                role = Role.Button
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xs),
    ) {
        Box(
            modifier = Modifier.size(InlySize.callButton).clip(CircleShape).background(fill),
            contentAlignment = Alignment.Center,
        ) {
            InlyIconImage(icon = icon, contentDescription = null, tint = tint)
        }
        // Подпись читает TalkBack у всей кнопки, поэтому у самого текста своей семантики нет.
        // Подпись не шире кнопки с запасом и до двух строк: длинная («Сменить камеру») не выталкивает соседние
        // кнопки за край узкого экрана (Galaxy Flip, C-0074).
        InlyText(
            text = title,
            modifier = Modifier
                .widthIn(max = InlySize.callButton + InlySpacing.l)
                .clearAndSetSemantics { },
            style = InlyTheme.typography.footnote,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

@InlyPreviews
@Composable
private fun InlyCallControlButtonPreview() {
    InlyPreviewSurface {
        InlyCallControlButton(icon = InlyIcon.MIC_OFF, title = stringResource(R.string.call_control_mute), onClick = {})
        InlyCallControlButton(
            icon = InlyIcon.SPEAKER,
            title = stringResource(R.string.call_route_speaker),
            onClick = {},
            style = InlyCallControlStyle.ON,
        )
        InlyCallControlButton(
            icon = InlyIcon.CALL_END,
            title = stringResource(R.string.call_control_end),
            onClick = {},
            style = InlyCallControlStyle.END,
        )
    }
}
