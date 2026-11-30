/*
 * InlyPrimaryButton.kt
 * Inly Android · Кит «Sova» · Компоненты · Кнопки
 *
 * Что делает: главная кнопка — капсула цвета тона с подписью и необязательной иконкой, четырёх размеров.
 * Зачем: главное действие экрана выглядит одинаково везде: «Начать разговор», «Согласен», «Далее», цена пакета.
 * Связи: размеры — InlyButtonSize, тон — InlyTone; вариант остановки — InlyDestructiveButton; аналог iOS —
 * `.buttonStyle(.inlyPrimary)`.
 */

package chat.inly.messenger.designsystem.components.buttons

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTone

/**
 * Главная кнопка. `title` уже локализован; `icon` — необязательная иконка слева от подписи; `tone` — цвет заливки
 * (акцент или коралл остановки); недоступная кнопка бледнеет.
 */
@Composable
public fun InlyPrimaryButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: InlyIcon? = null,
    size: InlyButtonSize = InlyButtonSize.HERO,
    tone: InlyTone = InlyTone.ACCENT,
    enabled: Boolean = true,
) {
    // Палитра темы: заливка — цвет тона; подпись у `HERO` — `onAccent`, у остальных — `onAccentDeep` (как на iOS).
    val colors = InlyTheme.colors
    val fill = colors.tone(tone)
    val ink = if (size == InlyButtonSize.HERO) colors.onAccent else colors.onAccentDeep
    // Стиль подписи размера: тот же считает общая ширина кнопок (rememberSovaButtonWidth).
    val style = size.labelStyle
    // Ширина: во всю строку или по содержимому, но не уже минимума (цена пакета).
    val width = if (size.fillsWidth) Modifier.fillMaxWidth() else Modifier.widthIn(min = InlySize.compactButtonMinWidth)
    Button(
        onClick = onClick,
        modifier = modifier.then(width).heightIn(min = size.minHeight),
        enabled = enabled,
        shape = InlyRadius.capsule,
        colors = ButtonDefaults.buttonColors(
            containerColor = fill,
            contentColor = ink,
            disabledContainerColor = fill.copy(alpha = InlyOpacity.disabled),
            disabledContentColor = ink.copy(alpha = InlyOpacity.partial),
        ),
        contentPadding = PaddingValues(horizontal = InlySpacing.buttonHorizontal),
    ) {
        if (icon != null) {
            InlyIconImage(icon = icon, contentDescription = null)
            Spacer(modifier = Modifier.width(InlySpacing.s))
        }
        InlyText(text = title, style = style, maxLines = 1)
    }
}

@InlyPreviews
@Composable
private fun InlyPrimaryButtonPreview() {
    InlyPreviewSurface {
        InlyPrimaryButton(
            title = stringResource(R.string.chat_list_newChat),
            onClick = {},
            icon = InlyIcon.START,
        )
        InlyPrimaryButton(
            title = stringResource(R.string.common_action_done),
            onClick = {},
            size = InlyButtonSize.WIDE,
        )
        InlyPrimaryButton(title = stringResource(R.string.common_action_next), onClick = {}, size = InlyButtonSize.TALL)
        InlyPrimaryButton(
            title = stringResource(R.string.paywall_action_topUp),
            onClick = {},
            size = InlyButtonSize.COMPACT,
        )
        InlyPrimaryButton(title = stringResource(R.string.common_action_next), onClick = {}, enabled = false)
    }
}
