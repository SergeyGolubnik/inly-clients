/*
 * InlyCard.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: карточка — столбец на полупрозрачной подложке с тонкой обводкой и скруглением 20.
 * Зачем: блоки экрана (маршрут, диалог, ошибка, пакет) выглядят одинаково; экраны не собирают подложку сами.
 * Связи: используют экраны и составные компоненты (InlyErrorCard); аналог iOS — `.inlyCard()`.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyKeyValueRow
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Карточка во всю ширину: содержимое столбцом с промежутком `spacing`, внутренний отступ 18. */
@Composable
public fun InlyCard(
    modifier: Modifier = Modifier,
    spacing: Dp = InlySpacing.m,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Палитра темы: заливка и обводка карточки.
    val colors = InlyTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(color = colors.surfaceCard, shape = InlyRadius.cardShape)
            .border(width = InlySize.hairline, color = colors.surfaceCardStroke, shape = InlyRadius.cardShape)
            .padding(InlySpacing.cardPadding),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

@InlyPreviews
@Composable
private fun InlyCardPreview() {
    InlyPreviewSurface {
        InlyCard(spacing = InlySpacing.ml) {
            InlyCardHeader(title = stringResource(R.string.settings_calls_header), icon = InlyIcon.HEADSET)
            InlyKeyValueRow(
                key = stringResource(R.string.settings_notifications_header),
                value = stringResource(R.string.settings_notifications_tips),
            )
        }
    }
}
