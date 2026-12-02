/*
 * InlyPinPad.kt
 * Inly Android · Дизайн-система · Код-пароль
 *
 * Что делает: точки введённых цифр кода и цифровая клавиатура 3×4 (цифры, «стереть»).
 * Зачем: экран блокировки и задание кода в Настройках выглядят одинаково (C-0047); размеры и цвета — только в ките.
 * Связи: InlySize.pinKey/pinDot, InlyColors; используют AppLockScreen и PinFlowDialog (:features).
 * Аналог на iOS — InlyPinPad в InlyKit.swift.
 */

package chat.inly.messenger.designsystem.components.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Точки кода: [filled] из [length] закрашены; [error] — красные (неверный код). */
@Composable
public fun InlyPinDots(filled: Int, length: Int, modifier: Modifier = Modifier, error: Boolean = false) {
    // Палитра темы.
    val colors = InlyTheme.colors
    // Цвет закрашенной точки.
    val tint = if (error) colors.error else colors.accent
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(InlySpacing.l)) {
        repeat(length) { index ->
            Box(
                modifier = Modifier
                    .size(InlySize.pinDot)
                    .clip(CircleShape)
                    .then(
                        if (index < filled) {
                            Modifier.background(tint)
                        } else {
                            Modifier.border(InlySize.hairline, colors.textSecondary, CircleShape)
                        },
                    ),
            )
        }
    }
}

/**
 * Цифровая клавиатура кода: 1–9, 0 и «стереть» ([deleteDescription] — подпись для чтения с экрана).
 * [enabled] = false — нажатия не принимаются (пауза после неверных попыток).
 */
@Composable
public fun InlyPinPad(
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    deleteDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.l)) {
        ROWS.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.screen)) {
                row.forEach { key ->
                    when (key) {
                        ' ' -> Box(Modifier.size(InlySize.pinKey))
                        DELETE -> PinKey(onDelete, enabled, tag = "pin_delete", description = deleteDescription) {
                            InlyIconImage(icon = InlyIcon.ARROW_LEFT, contentDescription = null)
                        }
                        else -> PinKey({ onDigit(key) }, enabled, tag = "pin_key_$key", description = key.toString()) {
                            InlyText(text = key.toString(), style = InlyTheme.typography.pageTitle)
                        }
                    }
                }
            }
        }
    }
}

/** Круглая кнопка клавиатуры. */
@Composable
private fun PinKey(
    onClick: () -> Unit,
    enabled: Boolean,
    tag: String,
    description: String,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(InlySize.pinKey)
            .clip(CircleShape)
            .background(InlyTheme.colors.controlFill)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Знак «стереть» в раскладке. */
private const val DELETE = '<'

/** Раскладка клавиатуры по строкам; пробел — пустое место. */
private val ROWS = listOf("123", "456", "789", " 0$DELETE").map(String::toList)

@InlyPreviews
@Composable
private fun InlyPinPadPreview() {
    InlyPreviewSurface {
        InlyPinDots(filled = 2, length = 4)
        InlyPinDots(filled = 4, length = 4, error = true)
        InlyPinPad(onDigit = {}, onDelete = {}, deleteDescription = "Delete")
    }
}
