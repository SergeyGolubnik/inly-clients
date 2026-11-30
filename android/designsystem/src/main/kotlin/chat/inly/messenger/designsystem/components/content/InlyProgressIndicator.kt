/*
 * InlyProgressIndicator.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: кольцо загрузки без процента цветом акцента.
 * Зачем: «идёт загрузка» и «идёт покупка» показываются одинаково на всех экранах; Material 3 вне кита запрещён.
 * Связи: экран покупки (каталог, кнопка пакета); аналог iOS — `ProgressView()`.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySize

/** Кольцо загрузки цвета акцента. */
@Composable
public fun InlyProgressIndicator(modifier: Modifier = Modifier) {
    // Палитра темы.
    val colors = InlyTheme.colors
    CircularProgressIndicator(
        modifier = modifier.size(InlySize.progressIndicator),
        color = colors.accent,
        strokeWidth = InlySize.progressIndicatorStroke,
        trackColor = colors.progressTrack,
    )
}

@InlyPreviews
@Composable
private fun InlyProgressIndicatorPreview() {
    InlyPreviewSurface {
        InlyProgressIndicator()
    }
}
