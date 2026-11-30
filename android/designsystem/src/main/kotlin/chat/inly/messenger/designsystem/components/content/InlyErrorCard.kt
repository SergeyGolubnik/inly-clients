/*
 * InlyErrorCard.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: карточка ошибки в двух раскладках — столбец «текст с иконкой + ряд действий» и строка «иконка,
 * текст, крестик».
 * Зачем: ошибки «Разговора» (с действиями «Открыть настройки», «Скрыть») и «Перевода» (закрываемые) выглядят
 * одинаково.
 * Связи: подложка — InlyCard; аналог iOS — InlyErrorCard.swift.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.buttons.InlySecondaryButton
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Карточка ошибки столбцом: текст с иконкой цвета предупреждения, под ним ряд действий `actions`. */
@Composable
public fun InlyErrorCard(
    message: String,
    modifier: Modifier = Modifier,
    icon: InlyIcon = InlyIcon.ERROR_CIRCLE,
    actions: @Composable RowScope.() -> Unit,
) {
    // Цвет предупреждения: им идут иконка и текст ошибки.
    val warning = InlyTheme.colors.warning
    InlyCard(modifier = modifier, spacing = InlySpacing.sm) {
        Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.s), verticalAlignment = Alignment.Top) {
            InlyIconImage(icon = icon, contentDescription = null, tint = warning)
            InlyText(text = message, style = InlyTheme.typography.subheadline, color = warning)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.l),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

/** Карточка ошибки строкой с крестиком; `dismissLabel` — подпись TalkBack у крестика, уже локализована. */
@Composable
public fun InlyErrorCard(
    message: String,
    dismissLabel: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    icon: InlyIcon = InlyIcon.ERROR_TRIANGLE,
) {
    InlyCard(modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.m), verticalAlignment = Alignment.Top) {
            InlyIconImage(icon = icon, contentDescription = null, tint = InlyTheme.colors.warning)
            InlyText(text = message, modifier = Modifier.weight(1f), style = InlyTheme.typography.subheadline)
            InlyIconButton(icon = InlyIcon.CLOSE, contentDescription = dismissLabel, onClick = onDismiss)
        }
    }
}

@InlyPreviews
@Composable
private fun InlyErrorCardPreview() {
    InlyPreviewSurface {
        InlyErrorCard(message = stringResource(R.string.common_error_microphoneDenied)) {
            InlySecondaryButton(title = stringResource(R.string.settings_calls_header), onClick = {})
            InlyQuietButton(title = stringResource(R.string.common_action_hide), onClick = {})
        }
        InlyErrorCard(
            message = stringResource(R.string.common_error_noInternet),
            dismissLabel = stringResource(R.string.common_action_dismissError_accessibility),
            onDismiss = {},
        )
    }
}
