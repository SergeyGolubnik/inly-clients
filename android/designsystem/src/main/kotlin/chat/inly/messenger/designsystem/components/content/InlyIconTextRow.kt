/*
 * InlyIconTextRow.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: пункт списка — иконка цвета акцента в колонке 22 dp и текст `callout`.
 * Зачем: пункты листа согласия и похожие перечни выровнены по одной колонке иконок.
 * Связи: используют лист согласия и онбординг; аналог iOS — InlyIconTextRow.swift.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Пункт списка с иконкой. `text` уже локализован; иконка украшает текст и от TalkBack скрыта. */
@Composable
public fun InlyIconTextRow(icon: InlyIcon, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
        verticalAlignment = Alignment.Top,
    ) {
        Box(modifier = Modifier.width(InlySize.iconColumn), contentAlignment = Alignment.Center) {
            InlyIconImage(icon = icon, contentDescription = null, tint = InlyTheme.colors.accent)
        }
        InlyText(text = text, modifier = Modifier.weight(1f), style = InlyTheme.typography.callout)
    }
}

@InlyPreviews
@Composable
private fun InlyIconTextRowPreview() {
    InlyPreviewSurface {
        InlyIconTextRow(icon = InlyIcon.START, text = stringResource(R.string.settings_notifications_tips))
        InlyIconTextRow(icon = InlyIcon.RETENTION, text = stringResource(R.string.settings_storage_title))
        InlyIconTextRow(icon = InlyIcon.PHONE, text = stringResource(R.string.chat_attach_kindPhoto))
    }
}
