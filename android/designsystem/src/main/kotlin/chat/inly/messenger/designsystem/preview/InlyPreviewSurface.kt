/*
 * InlyPreviewSurface.kt
 * Inly Android · Кит «Sova» · Превью
 *
 * Что делает: холст превью — тема приложения, фон экрана, отступ и столбец с промежутком.
 * Зачем: превью компонентов и экранов выглядят как на настоящем экране и не повторяют обёртку в каждом файле.
 * Связи: используют функции превью в :designsystem и :features вместе с аннотацией InlyPreviews; аналог iOS —
 * `.inlyPreviewCanvas()`.
 */

package chat.inly.messenger.designsystem.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Холст превью: содержимое столбцом на фоне экрана в теме приложения. */
@Composable
public fun InlyPreviewSurface(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    InlyTheme {
        Column(
            modifier = modifier
                .background(InlyTheme.colors.screenBackground)
                .padding(InlySpacing.screenPadding),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.m),
            content = content,
        )
    }
}

@InlyPreviews
@Composable
private fun InlyPreviewSurfacePreview() {
    InlyPreviewSurface {
        InlyText(text = stringResource(R.string.chat_list_title))
    }
}
