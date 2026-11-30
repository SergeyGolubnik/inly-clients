/*
 * InlyUnreadBadge.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: счётчик непрочитанных в строке чата — акцентная капсула с числом; больше 99 — «99+».
 * Зачем: список «Чаты» как в WhatsApp (владелец 12.10, iOS).
 * Связи: InlyText; рисует строка чата в :features. Аналог на iOS — InlyUnreadBadge.swift.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Больше этого числа — «99+». */
private const val MAX_SHOWN = 99

/** Счётчик непрочитанных [count] (> 0). */
@Composable
public fun InlyUnreadBadge(count: Int, modifier: Modifier = Modifier) {
    // Палитра темы.
    val colors = InlyTheme.colors
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = InlySize.unreadBadge, minHeight = InlySize.unreadBadge)
            .background(colors.accent, InlyRadius.capsule)
            .padding(horizontal = InlySpacing.badgeHorizontal),
        contentAlignment = Alignment.Center,
    ) {
        InlyText(
            text = if (count > MAX_SHOWN) "$MAX_SHOWN+" else count.toString(),
            style = InlyTheme.typography.caption2Bold,
            color = colors.onAccent,
            maxLines = 1,
        )
    }
}

@InlyPreviews
@Composable
private fun InlyUnreadBadgePreview() {
    InlyPreviewSurface {
        InlyUnreadBadge(count = 1)
        InlyUnreadBadge(count = 12)
        InlyUnreadBadge(count = 140)
    }
}
