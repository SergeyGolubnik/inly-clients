/*
 * InlyBadge.kt
 * Inly Android · Кит «Sova» · Компоненты · Метки
 *
 * Что делает: бейдж-капсула жирным мелким текстом на полупрозрачной заливке цвета тона («LIVE»).
 * Зачем: короткая метка состояния в шапке экрана.
 * Связи: тон — InlyTone; аналог iOS — InlyBadge.swift.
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

/** Бейдж. `title` уже локализован; `tone` — цвет текста и заливки. */
@Composable
public fun InlyBadge(title: String, modifier: Modifier = Modifier, tone: InlyTone = InlyTone.ACCENT) {
    // Цвет тона: им пишется текст, им же (полупрозрачно) залита капсула.
    val color = InlyTheme.colors.tone(tone)
    InlyText(
        text = title,
        modifier = modifier
            .background(color = color.copy(alpha = InlyOpacity.badgeFill), shape = InlyRadius.capsule)
            .padding(horizontal = InlySpacing.badgeHorizontal, vertical = InlySpacing.badgeVertical),
        style = InlyTheme.typography.caption2Bold,
        color = color,
        maxLines = 1,
    )
}

@InlyPreviews
@Composable
private fun InlyBadgePreview() {
    InlyPreviewSurface {
        InlyBadge(title = stringResource(R.string.chat_status_sent))
        InlyBadge(title = stringResource(R.string.paywall_balance_empty), tone = InlyTone.USER)
    }
}
