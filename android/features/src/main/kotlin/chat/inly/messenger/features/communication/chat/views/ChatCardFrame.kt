/*
 * ChatCardFrame.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: общий вид крупных карточек ленты: рамка, цитата ответа, большой значок и статус доставки словами.
 * Зачем: отметка и геопозиция выглядят одинаково (C-0121, C-0118).
 * Связи: ChatArrivalCard, ChatLocationCard; цитата и цвета статуса — ChatBubbleItem.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow

/**
 * Рамка карточки строки [row]: своя — у правого края с заливкой акцента, чужая — у левого.
 *
 * @param onClick обычное касание.
 * @param onMenu долгое касание: меню сообщения.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChatCardFrame(
    row: ChatMessageRow,
    actions: ChatMessageActions,
    onClick: () -> Unit,
    onMenu: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = InlyTheme.colors
    val fill = when {
        row.highlighted -> colors.accent.copy(alpha = InlyOpacity.chipFill * 2).compositeOver(colors.screenBackground)
        row.isMine -> colors.accent.copy(alpha = InlyOpacity.bannerFill).compositeOver(colors.screenBackground)
        else -> colors.surfaceCard
    }
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (row.isMine) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = InlySize.illustrationCanvas)
                .clip(InlyRadius.cardShape)
                .background(fill)
                .border(InlySize.hairline, colors.surfaceCardStroke, InlyRadius.cardShape)
                .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onMenu)
                .padding(InlySpacing.l),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
        ) {
            if (row.quoteTitle != null || row.quoteText != null) StickerQuote(row, actions)
            content()
            row.reaction?.let { InlyText(text = it, style = InlyTheme.typography.body) }
        }
    }
}

/** Крупный значок карточки в круге акцента. */
@Composable
internal fun ChatCardIcon(icon: InlyIcon) {
    Box(
        modifier = Modifier.size(InlySize.markHeader).clip(InlyRadius.circle).background(InlyTheme.colors.accent),
        contentAlignment = Alignment.Center,
    ) {
        InlyIconImage(
            icon = icon,
            contentDescription = null,
            tint = InlyTheme.colors.onAccent,
            size = InlySize.phaseSymbol,
        )
    }
}

/** Доставка словами и значком; у чужого сообщения её нет. Отказ — кнопка повтора. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChatCardStatus(row: ChatMessageRow, actions: ChatMessageActions) {
    val text = (row.footnote ?: row.statusLabel)?.resolve() ?: return
    val color = if (row.footnoteIsError) InlyTheme.colors.warning else InlyTheme.colors.textSecondary
    Row(
        modifier = if (row.canRetry) {
            Modifier
                .heightIn(min = InlySize.touchTarget)
                .combinedClickable(role = Role.Button, onClick = { actions.onRetry(row) })
        } else {
            Modifier
        },
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        metaStatusIcon(row.status)?.let {
            InlyIconImage(icon = it, contentDescription = null, tint = statusTint(row.status), size = InlySize.icon)
        }
        InlyText(text = text, style = InlyTheme.typography.callout, color = color)
    }
}
