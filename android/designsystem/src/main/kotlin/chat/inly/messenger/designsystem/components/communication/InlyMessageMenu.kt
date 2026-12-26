/*
 * InlyMessageMenu.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: меню сообщения по долгому касанию: ряд быстрых реакций (выбранная подсвечена) и список действий —
 * ответить, переслать, копировать, изменить, перевести, закрепить, удалить.
 * Зачем: контекстное меню сообщения «как в WhatsApp» (ADR-0044 iOS: «Перевести» — за счёт переводящего); пункты
 * приходят готовыми, поэтому одно меню подходит и своим, и чужим сообщениям.
 * Связи: InlyMenuItem, InlyIconImage; рисует экран чата у пузыря. Аналог на iOS — contextMenu ChatMessageView.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyReadingWindow
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySpacing
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Меню сообщения. [reactions] — быстрые реакции, [selectedReaction] — выбранная сейчас, [onReact] — выбор реакции;
 * [items] — действия. Пустой список реакций убирает ряд (удалённое и неотправленное сообщение).
 */
@Composable
public fun InlyMessageMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    reactions: ImmutableList<String>,
    selectedReaction: String?,
    onReact: (String) -> Unit,
    items: ImmutableList<InlyMenuItem>,
    modifier: Modifier = Modifier,
) {
    // Палитра темы.
    val colors = InlyTheme.colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = modifier,
        containerColor = colors.surfaceCard,
    ) {
        InlyReadingWindow {
            if (reactions.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(horizontal = InlySpacing.m, vertical = InlySpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
                ) {
                    reactions.forEach { emoji ->
                        InlyText(
                            text = emoji,
                            modifier = Modifier
                                .background(reactionFill(emoji == selectedReaction), InlyRadius.circle)
                                .clickable(role = Role.Button) {
                                    onDismiss()
                                    onReact(emoji)
                                }
                                .padding(InlySpacing.xs),
                            style = InlyTheme.typography.headline,
                        )
                    }
                }
            }
            items.forEach { item ->
                DropdownMenuItem(
                    text = { InlyText(text = item.title, color = colors.textPrimary) },
                    onClick = {
                        onDismiss()
                        item.onClick()
                    },
                    colors = MenuDefaults.itemColors(textColor = colors.textPrimary),
                )
            }
        }
    }
}

/** Заливка кружка реакции: выбранная подсвечена. */
@Composable
private fun reactionFill(selected: Boolean): Color {
    // Палитра темы.
    val colors = InlyTheme.colors
    return if (selected) colors.accent.copy(alpha = InlyOpacity.chipFill) else colors.surfaceCard
}

@InlyPreviews
@Composable
private fun InlyMessageMenuPreview() {
    InlyPreviewSurface {
        InlyMessageMenu(
            expanded = true,
            onDismiss = {},
            reactions = persistentListOf("👍", "❤️", "😂", "😮", "😢", "🙏"),
            selectedReaction = "👍",
            onReact = {},
            items = persistentListOf(
                InlyMenuItem("Reply", {}),
                InlyMenuItem("Forward", {}),
                InlyMenuItem("Delete", {}),
            ),
        )
    }
}
