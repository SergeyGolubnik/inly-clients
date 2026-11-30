/*
 * InlySecondaryButton.kt
 * Inly Android · Кит «Sova» · Компоненты · Кнопки
 *
 * Что делает: второстепенная кнопка — капсула с приглушённой заливкой и подписью цвета акцента.
 * Зачем: действие рядом с главным («Посмотреть», «Переподключить») заметно, но не спорит с главной кнопкой.
 * Связи: аналог iOS — `.buttonStyle(.inlySecondary)` (системная `.bordered`).
 */

package chat.inly.messenger.designsystem.components.buttons

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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

/**
 * Второстепенная кнопка. `title` уже локализован; `fullWidth` растягивает её во всю ширину («Посмотреть» в
 * карточке разговора).
 */
@Composable
public fun InlySecondaryButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: InlyIcon? = null,
    fullWidth: Boolean = false,
    enabled: Boolean = true,
) {
    // Палитра темы: приглушённая заливка, подпись цвета акцента.
    val colors = InlyTheme.colors
    // Во всю ширину кнопка выше: это отдельная строка, а не пункт в ряду.
    val size = if (fullWidth) {
        Modifier.fillMaxWidth().heightIn(min = InlySize.buttonWide)
    } else {
        Modifier.heightIn(min = InlySize.buttonCompact)
    }
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.then(size),
        enabled = enabled,
        shape = InlyRadius.capsule,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = colors.controlFill,
            contentColor = colors.accent,
            disabledContainerColor = colors.controlFill.copy(alpha = InlyOpacity.bannerFill),
            disabledContentColor = colors.textSecondary,
        ),
        contentPadding = PaddingValues(horizontal = InlySpacing.buttonHorizontal),
    ) {
        if (icon != null) {
            InlyIconImage(icon = icon, contentDescription = null)
            Spacer(modifier = Modifier.width(InlySpacing.s))
        }
        InlyText(text = title, style = InlyTheme.typography.body, maxLines = 1)
    }
}

@InlyPreviews
@Composable
private fun InlySecondaryButtonPreview() {
    InlyPreviewSurface {
        InlySecondaryButton(title = stringResource(R.string.settings_calls_header), onClick = {})
        InlySecondaryButton(
            title = stringResource(R.string.common_action_next),
            onClick = {},
            icon = InlyIcon.LOOK,
            fullWidth = true,
        )
        InlySecondaryButton(title = stringResource(R.string.paywall_action_refresh), onClick = {}, enabled = false)
    }
}
