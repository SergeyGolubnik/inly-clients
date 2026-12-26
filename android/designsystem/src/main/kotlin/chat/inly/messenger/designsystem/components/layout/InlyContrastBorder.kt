/*
 * InlyContrastBorder.kt
 * Inly Android · Кит «Sova» · Компоненты · Раскладка
 *
 * Что делает: граница пузыря и поля при «Высоком контрасте» (C-0126, ADR-116); без него ничего не рисует.
 * Зачем: в контрастной палитре фон и карточка одного цвета — белый пузырь на белом фоне без границы не виден.
 * Связи: InlyMessageBubble, InlyEventBubble, InlySearchField; iOS — inlyContrastStroke в InlyBackdrop.swift.
 */

package chat.inly.messenger.designsystem.components.layout

import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySize

/** Граница формы [shape], видна только при высоком контрасте. */
@Composable
public fun Modifier.inlyContrastBorder(shape: Shape): Modifier =
    if (InlyTheme.reading.highContrast) border(InlySize.hairline, InlyTheme.colors.surfaceCardStroke, shape) else this
