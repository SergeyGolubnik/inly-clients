/*
 * InlyHintText.kt
 * Inly Android · Кит «Sova» · Компоненты · Текст
 *
 * Что делает: поясняющий текст вторичного цвета — подсказка или мета-строка.
 * Зачем: пояснения под карточками и кнопками выглядят одинаково на всех экранах.
 * Связи: вид — InlyHintKind; аналог iOS — InlyHintText.swift.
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

/** Поясняющий текст. `text` уже локализован; `kind` задаёт кегль, `textAlign` — выравнивание строк. */
@Composable
public fun InlyHintText(
    text: String,
    modifier: Modifier = Modifier,
    kind: InlyHintKind = InlyHintKind.HINT,
    textAlign: TextAlign? = null,
) {
    InlyText(
        text = text,
        modifier = modifier,
        style = if (kind == InlyHintKind.HINT) InlyTheme.typography.caption else InlyTheme.typography.caption2,
        color = InlyTheme.colors.textSecondary,
        textAlign = textAlign,
    )
}

@InlyPreviews
@Composable
private fun InlyHintTextPreview() {
    InlyPreviewSurface {
        InlyHintText(text = stringResource(R.string.chat_search_prompt))
        InlyHintText(text = stringResource(R.string.settings_storage_footer), kind = InlyHintKind.META)
    }
}
