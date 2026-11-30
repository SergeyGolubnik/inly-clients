/*
 * InlyStatusText.kt
 * Inly Android · Кит «Sova» · Компоненты · Текст
 *
 * Что делает: строка статуса — разговора («Слушаю…») или настройки («в порядке» / «не настроено»).
 * Зачем: статус читается одинаково на всех экранах; цвет несёт смысл, а не украшение.
 * Связи: вид — InlyStatusKind; аналог iOS — InlyStatusText.swift.
 */

package chat.inly.messenger.designsystem.components.text

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme

/** Строка статуса. `text` уже локализован; кегль, цвет и выравнивание задаёт `kind`. */
@Composable
public fun InlyStatusText(text: String, modifier: Modifier = Modifier, kind: InlyStatusKind = InlyStatusKind.SESSION) {
    // Палитра и стили темы.
    val colors = InlyTheme.colors
    val typography = InlyTheme.typography
    when (kind) {
        InlyStatusKind.SESSION ->
            InlyText(text = text, modifier = modifier, style = typography.subheadline, textAlign = TextAlign.Center)
        InlyStatusKind.COMPACT ->
            InlyText(
                text = text,
                modifier = modifier,
                style = typography.footnote,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        InlyStatusKind.OK ->
            InlyText(text = text, modifier = modifier, style = typography.footnote, color = colors.accent)
        InlyStatusKind.WARNING ->
            InlyText(text = text, modifier = modifier, style = typography.footnote, color = colors.warning)
    }
}

@InlyPreviews
@Composable
private fun InlyStatusTextPreview() {
    InlyPreviewSurface {
        InlyStatusText(text = stringResource(R.string.chat_status_sending))
        InlyStatusText(text = stringResource(R.string.chat_status_sent), kind = InlyStatusKind.COMPACT)
        InlyStatusText(text = stringResource(R.string.chat_status_delivered), kind = InlyStatusKind.OK)
        InlyStatusText(text = stringResource(R.string.chat_status_failed), kind = InlyStatusKind.WARNING)
    }
}
