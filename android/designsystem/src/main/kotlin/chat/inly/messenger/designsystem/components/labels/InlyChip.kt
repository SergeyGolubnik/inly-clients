/*
 * InlyChip.kt
 * Inly Android · Кит «Sova» · Компоненты · Метки
 *
 * Что делает: чип-капсула мелким полужирным текстом на полупрозрачной заливке цвета тона («популярный»).
 * Зачем: короткая пометка у элемента списка (пакет в paywall).
 * Связи: тон — InlyTone; аналог iOS — InlyChip.swift.
 */

package chat.inly.messenger.designsystem.components.labels

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTone

/** Чип. `title` уже локализован; `tone` — цвет текста и заливки. */
@Composable
public fun InlyChip(title: String, modifier: Modifier = Modifier, tone: InlyTone = InlyTone.OTHER) {
    // Цвет тона: им пишется текст, им же (полупрозрачно) залита капсула.
    val color = InlyTheme.colors.tone(tone)
    InlyText(
        text = title,
        modifier = modifier
            .background(color = color.copy(alpha = InlyOpacity.chipFill), shape = InlyRadius.capsule)
            .padding(horizontal = InlySpacing.chipHorizontal, vertical = InlySpacing.chipVertical),
        style = InlyTheme.typography.caption2Semibold,
        color = color,
        maxLines = 1,
    )
}

@InlyPreviews
@Composable
private fun InlyChipPreview() {
    InlyPreviewSurface {
        InlyChip(title = stringResource(R.string.paywall_pack_badge_popular))
        InlyChip(title = stringResource(R.string.chat_status_delivered), tone = InlyTone.ACCENT)
        InlyChip(title = stringResource(R.string.chat_status_failed), tone = InlyTone.WARNING)
    }
}
