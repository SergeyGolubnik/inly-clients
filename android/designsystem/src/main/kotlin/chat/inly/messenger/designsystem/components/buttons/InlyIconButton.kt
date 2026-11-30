/*
 * InlyIconButton.kt
 * Inly Android · Кит «Sova» · Компоненты · Кнопки
 *
 * Что делает: кнопка-иконка с обязательной подписью для TalkBack; три вида — обычная, в капсуле, приглушённая.
 * Зачем: у кнопки без текста всегда есть подпись доступности и зона нажатия не меньше 48 dp.
 * Связи: виды — InlyIconButtonStyle, иконки — InlyIcon; аналог iOS — InlyIconButton.swift.
 */

package chat.inly.messenger.designsystem.components.buttons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Кнопка-иконка. `contentDescription` — подпись TalkBack, уже локализована. */
@Composable
public fun InlyIconButton(
    icon: InlyIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: InlyIconButtonStyle = InlyIconButtonStyle.PLAIN,
    enabled: Boolean = true,
) {
    // Палитра темы: акцент и приглушённая заливка для вида в капсуле, вторичный цвет — для приглушённого.
    val colors = InlyTheme.colors
    if (style == InlyIconButtonStyle.BORDERED) {
        FilledTonalIconButton(
            onClick = onClick,
            modifier = modifier.size(width = InlySize.borderedIconWidth, height = InlySize.borderedIconHeight),
            enabled = enabled,
            shape = InlyRadius.capsule,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = colors.controlFill,
                contentColor = colors.accent,
            ),
        ) {
            InlyIconImage(icon = icon, contentDescription = contentDescription)
        }
    } else {
        IconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
            InlyIconImage(
                icon = icon,
                contentDescription = contentDescription,
                tint = if (style == InlyIconButtonStyle.MUTED) colors.textSecondary else LocalContentColor.current,
            )
        }
    }
}

@InlyPreviews
@Composable
private fun InlyIconButtonPreview() {
    InlyPreviewSurface {
        Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.xl)) {
            InlyIconButton(
                icon = InlyIcon.SETTINGS,
                contentDescription = stringResource(R.string.common_screen_settings),
                onClick = {},
            )
            InlyIconButton(
                icon = InlyIcon.SWAP_LANGUAGES,
                contentDescription = stringResource(R.string.common_action_close),
                onClick = {},
                style = InlyIconButtonStyle.BORDERED,
            )
            InlyIconButton(
                icon = InlyIcon.REMOVE_ITEM,
                contentDescription = stringResource(R.string.common_action_delete),
                onClick = {},
                style = InlyIconButtonStyle.MUTED,
            )
        }
    }
}
