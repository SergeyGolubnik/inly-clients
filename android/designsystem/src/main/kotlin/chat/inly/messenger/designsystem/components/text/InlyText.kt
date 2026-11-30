/*
 * InlyText.kt
 * Inly Android · Кит «Sova» · Компоненты · Текст
 *
 * Что делает: показывает текст стилем кита; цвет по умолчанию — цвет содержимого окружения (основной текст темы,
 * подпись на кнопке).
 * Зачем: экраны не подключают `Text` из Material напрямую (правило R3) и не могут показать текст без стиля кита.
 * Связи: стили — InlyTheme.typography; используют все компоненты кита и экраны. Строка приходит уже
 * локализованной: `stringResource(…)` или `UiText.resolve()`; литералом её не пишут (правило R4).
 */

package chat.inly.messenger.designsystem.components.text

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme

/**
 * Размеченный текст стилем кита (жирный, ссылки): ссылки нажимаются системой.
 */
@Composable
public fun InlyText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = InlyTheme.typography.body,
    color: Color = Color.Unspecified,
) {
    Text(text = text, modifier = modifier, style = style, color = color)
}

/**
 * Текст стилем кита. `color` не задан — берётся цвет содержимого окружения; `maxLines` ограничивает число строк,
 * лишнее обрезается многоточием.
 */
@Composable
public fun InlyText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = InlyTheme.typography.body,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        text = text,
        modifier = modifier,
        style = style,
        color = color,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@InlyPreviews
@Composable
private fun InlyTextPreview() {
    InlyPreviewSurface {
        InlyText(text = stringResource(R.string.chat_list_title), style = InlyTheme.typography.heroDisplay)
        InlyText(text = stringResource(R.string.chat_status_sending))
        InlyText(
            text = stringResource(R.string.chat_search_prompt),
            style = InlyTheme.typography.caption,
            color = InlyTheme.colors.textSecondary,
            maxLines = 2,
        )
    }
}
