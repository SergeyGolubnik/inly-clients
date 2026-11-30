/*
 * InlyInlineBanner.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: встроенный баннер-кнопка — иконка, текст и подпись действия справа на полупрозрачной заливке тона.
 * Зачем: предупреждение прямо в ленте экрана (низкий баланс → «Пополнить»), нажимается целиком.
 * Связи: тон — InlyTone; аналог iOS — InlyInlineBanner.swift.
 */

package chat.inly.messenger.designsystem.components.content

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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.core.R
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

/** Встроенный баннер. Тексты уже локализованы; нажатие в любом месте вызывает `onClick`. */
@Composable
public fun InlyInlineBanner(
    icon: InlyIcon,
    message: String,
    actionTitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: InlyTone = InlyTone.USER,
) {
    // Цвет тона: текст, иконка и полупрозрачная заливка.
    val color = InlyTheme.colors.tone(tone)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.touchTarget)
            .clip(InlyRadius.bannerShape)
            .background(color.copy(alpha = InlyOpacity.bannerFill))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(InlySpacing.bannerPadding),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyIconImage(icon = icon, contentDescription = null, tint = color)
        InlyText(text = message, modifier = Modifier.weight(1f), style = InlyTheme.typography.footnote, color = color)
        InlyText(text = actionTitle, style = InlyTheme.typography.footnoteEmphasized, color = color, maxLines = 1)
    }
}

@InlyPreviews
@Composable
private fun InlyInlineBannerPreview() {
    InlyPreviewSurface {
        InlyInlineBanner(
            icon = InlyIcon.LOW_BALANCE,
            message = stringResource(
                R.string.paywall_reason_lowBalance,
                pluralStringResource(R.plurals.wallet_tokens, 5, 5),
            ),
            actionTitle = stringResource(R.string.paywall_action_topUp),
            onClick = {},
        )
    }
}
