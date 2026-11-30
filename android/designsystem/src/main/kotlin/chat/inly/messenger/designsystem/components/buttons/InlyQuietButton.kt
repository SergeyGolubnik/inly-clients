/*
 * InlyQuietButton.kt
 * Inly Android · Кит «Sova» · Компоненты · Кнопки
 *
 * Что делает: тихая текстовая кнопка вторичного цвета, без заливки и рамки.
 * Зачем: необязательные действия («Скрыть», «Не сейчас», «Очистить») не отвлекают от главного.
 * Связи: аналог iOS — `.buttonStyle(.inlyQuiet)`.
 */

package chat.inly.messenger.designsystem.components.buttons

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Тихая кнопка. `title` уже локализован; `fullWidth` растягивает область нажатия во всю ширину с подписью по
 * центру («Не сейчас» в согласии); `style` — стиль подписи (в надзаголовке секции — `caption`).
 */
@Composable
public fun InlyQuietButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fullWidth: Boolean = false,
    enabled: Boolean = true,
    style: TextStyle = InlyTheme.typography.subheadline,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier
            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = InlySize.buttonCompact),
        enabled = enabled,
        shape = InlyRadius.capsule,
        colors = ButtonDefaults.textButtonColors(contentColor = InlyTheme.colors.textSecondary),
        contentPadding = PaddingValues(horizontal = InlySpacing.m),
    ) {
        InlyText(text = title, style = style, maxLines = 1)
    }
}

@InlyPreviews
@Composable
private fun InlyQuietButtonPreview() {
    InlyPreviewSurface {
        InlyQuietButton(title = stringResource(R.string.common_action_hide), onClick = {})
        InlyQuietButton(title = stringResource(R.string.common_action_cancel), onClick = {}, fullWidth = true)
        InlyQuietButton(
            title = stringResource(R.string.common_action_cancel),
            onClick = {},
            style = InlyTheme.typography.caption,
        )
    }
}
