/*
 * InlyDaySeparator.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: разделитель ленты чата — капсула по центру с днём («Сегодня», «Вчера», дата) или с акцентной подписью
 * «Новые сообщения».
 * Зачем: лента «как в WhatsApp»: дни и первое непрочитанное видны сразу (владелец 12.10, iOS).
 * Связи: рисует лента экрана чата; заголовок для TalkBack. Аналог на iOS — InlyDaySeparator.swift.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Разделитель дня. [highlighted] — акцентом («Новые сообщения»). */
@Composable
public fun InlyDaySeparator(title: String, modifier: Modifier = Modifier, highlighted: Boolean = false) {
    // Палитра темы.
    val colors = InlyTheme.colors
    Box(
        modifier = modifier.fillMaxWidth().padding(vertical = InlySpacing.xs).semantics { heading() },
        contentAlignment = Alignment.Center,
    ) {
        InlyText(
            text = title,
            modifier = Modifier
                .background(colors.surfaceCard, InlyRadius.capsule)
                .padding(horizontal = InlySpacing.chipHorizontal, vertical = InlySpacing.chipVertical),
            style = InlyTheme.typography.captionBold,
            color = if (highlighted) colors.accent else colors.textSecondary,
            maxLines = 1,
        )
    }
}

@InlyPreviews
@Composable
private fun InlyDaySeparatorPreview() {
    InlyPreviewSurface {
        InlyDaySeparator(title = "Today")
        InlyDaySeparator(title = "New messages", highlighted = true)
    }
}
