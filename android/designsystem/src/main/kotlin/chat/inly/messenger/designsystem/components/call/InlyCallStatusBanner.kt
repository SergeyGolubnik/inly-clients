/*
 * InlyCallStatusBanner.kt
 * Inly Android · Кит «Sova» · Компоненты · Звонок
 *
 * Что делает: плашка состояния звонка: «Связь восстанавливается», «Звонок на удержании» с кнопкой «Продолжить»,
 * «Баланс заканчивается», «Звонок без перевода». Иконка, текст в тоне и необязательное действие справа.
 * Зачем: все предупреждения поверх разговора выглядят одинаково (как iOS `InlyCallStatusBanner`); без действия плашка
 * не нажимается и не обещает ничего лишнего.
 * Связи: тоны — InlyTone, иконки — InlyIcon; ближайший родственник — InlyInlineBanner (там действие обязательно).
 */

package chat.inly.messenger.designsystem.components.call

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTone

/** Плашка состояния звонка; [actionTitle] и [onAction] задаются вместе. */
@Composable
public fun InlyCallStatusBanner(
    icon: InlyIcon,
    message: String,
    modifier: Modifier = Modifier,
    tone: InlyTone = InlyTone.USER,
    actionTitle: String? = null,
    onAction: () -> Unit = {},
) {
    // Цвет тона: текст, иконка и полупрозрачная заливка.
    val color = InlyTheme.colors.tone(tone)
    // Нажимается только плашка с действием.
    val clickable = if (actionTitle != null) Modifier.clickable(role = Role.Button, onClick = onAction) else Modifier
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.touchTarget)
            .clip(InlyRadius.bannerShape)
            .background(color.copy(alpha = InlyOpacity.bannerFill))
            .then(clickable)
            .padding(InlySpacing.bannerPadding),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyIconImage(icon = icon, contentDescription = null, tint = color)
        InlyText(text = message, modifier = Modifier.weight(1f), style = InlyTheme.typography.footnote, color = color)
        if (actionTitle != null) {
            InlyText(text = actionTitle, style = InlyTheme.typography.footnoteEmphasized, color = color, maxLines = 1)
        }
    }
}

@InlyPreviews
@Composable
private fun InlyCallStatusBannerPreview() {
    InlyPreviewSurface {
        InlyCallStatusBanner(
            icon = InlyIcon.PHASE_CONNECTING,
            message = stringResource(R.string.call_state_reconnecting),
            tone = InlyTone.WARNING,
        )
        InlyCallStatusBanner(
            icon = InlyIcon.CALL_ON_HOLD,
            message = stringResource(R.string.call_state_onHold),
            tone = InlyTone.WARNING,
            actionTitle = stringResource(R.string.call_holdResume),
            onAction = {},
        )
    }
}
