/*
 * InlyButtonWidth.kt
 * Inly Android · Кит «Sova» · Компоненты · Кнопки
 *
 * Что делает: считает общую ширину кнопок размера «по содержимому» под самую длинную из подписей.
 * Зачем: кнопки цен пакетов стоят столбиком в разных карточках: одна ширина даёт ровный край и не даёт цене
 * сжаться (04.10: «1 690,00 ₽» сжималась до многоточия). Стиль подписи и поля — те же, что у InlyPrimaryButton,
 * поэтому расчёт живёт в ките, а не в экране.
 * Связи: стиль подписи — InlyButtonSize.labelStyle, поля — InlySpacing.buttonHorizontal; пользуется
 * PaywallPacksSection.
 */

package chat.inly.messenger.designsystem.components.buttons

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Ширина кнопки размера [size] под самую длинную из подписей [titles] (уже локализованных): подпись, поля кнопки и
 * запас на округление; не уже минимума кита. Пересчитывается при смене подписей, шрифта и масштаба текста.
 */
@Composable
public fun rememberSovaButtonWidth(titles: List<String>, size: InlyButtonSize = InlyButtonSize.COMPACT): Dp {
    // Измеритель текста, плотность экрана с масштабом шрифта и стиль подписи кнопки.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = size.labelStyle
    // Самая широкая подпись, px.
    val widest = remember(titles, style, density) {
        titles.maxOfOrNull { title -> measurer.measure(title, style, maxLines = 1).size.width } ?: 0
    }
    // Подпись, поля с двух сторон и запас на округление.
    val width = with(density) { widest.toDp() } + InlySpacing.buttonHorizontal * 2 + InlySpacing.xxs
    return maxOf(width, InlySize.compactButtonMinWidth)
}

@InlyPreviews
@Composable
private fun InlyButtonWidthPreview() {
    InlyPreviewSurface {
        // Подписи образца: короткая и длинная — кнопки одной ширины.
        val titles = listOf(
            stringResource(R.string.common_action_done),
            stringResource(R.string.common_action_close),
        )
        val width = rememberSovaButtonWidth(titles) // общая ширина
        Column {
            titles.forEach { title ->
                InlyPrimaryButton(
                    title = title,
                    onClick = {},
                    modifier = Modifier.width(width),
                    size = InlyButtonSize.COMPACT,
                )
                Spacer(modifier = Modifier.height(InlySpacing.s))
            }
        }
    }
}
