/*
 * InlyButtonSize.kt
 * Inly Android · Кит «Sova» · Компоненты · Кнопки
 *
 * Что делает: перечисляет размеры главной кнопки и отдаёт её высоту, стиль подписи и поведение по ширине.
 * Зачем: размер кнопки — смысловой выбор (главное действие экрана, согласие, онбординг, цена), а не числа.
 * Связи: использует InlyPrimaryButton, InlyDestructiveButton и rememberSovaButtonWidth; аналог iOS —
 * InlyButtonSize.swift (размера часов на Android нет).
 */

package chat.inly.messenger.designsystem.components.buttons

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySize

/** Размер главной кнопки. */
public enum class InlyButtonSize {
    /** Во всю ширину, самая высокая, подпись `headline`: «Начать разговор», «Начать перевод». */
    HERO,

    /** Во всю ширину, обычной высоты: «Согласен» (лист согласия). */
    WIDE,

    /** Во всю ширину, повыше: «Далее» в онбординге. */
    TALL,

    /** По содержимому, не уже 64 dp: цена пакета в paywall. */
    COMPACT,
    ;

    /** Кнопка растягивается во всю ширину. */
    public val fillsWidth: Boolean
        get() = this != COMPACT

    /** Стиль подписи: у `HERO` — `headline`, у остальных — полужирный основной (как на iOS). */
    public val labelStyle: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = if (this == HERO) InlyTheme.typography.headline else InlyTheme.typography.bodyEmphasized

    /** Минимальная высота кнопки. */
    public val minHeight: Dp
        get() = when (this) {
            HERO -> InlySize.buttonHero
            WIDE -> InlySize.buttonWide
            TALL -> InlySize.buttonTall
            COMPACT -> InlySize.buttonCompact
        }
}
