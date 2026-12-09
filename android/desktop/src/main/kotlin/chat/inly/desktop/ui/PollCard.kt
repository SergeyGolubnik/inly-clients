/*
 * PollCard.kt
 * Inly · Десктоп · Чаты · Опросы
 *
 * Что делает: опрос группы в пузыре десктопа (C-0070, ADR-077): вопрос, варианты с долями после голоса, щелчок —
 * голос (в опросе с несколькими ответами — отметки и кнопка «Голосовать»), «Отменить голос» и «Закрыть опрос».
 * Зачем: десктоп видит опрос и голосует наравне с телефоном; создаёт опрос — телефон (как таймер исчезающих, ADR-075).
 * Связи: MessageBubble в ChatPane; AppState.votePoll / closePoll; итог считает ChatPoll; образец — Android ChatPollCard.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.ChatPoll

/** Доля в процентах. */
private const val PERCENT = 100

/**
 * Опрос сообщения [message] ([poll]); [myMemberId] — мой участник группы. [onVote] — голос номерами вариантов (пусто —
 * отозвать), [onClose] — закрыть свой опрос.
 */
@Composable
internal fun PollCard(
    message: ChatMessage,
    poll: ChatPoll,
    myMemberId: String?,
    onVote: (List<Int>) -> Unit,
    onClose: () -> Unit,
) {
    val colors = InlyDesktop.colors
    val mine = poll.choicesOf(myMemberId)
    val canVote = !poll.closed && !message.deleted && message.deliverAt == null && myMemberId != null
    val results = poll.showsResults(myMemberId, message.outgoing)
    // Отметки в опросе с несколькими ответами до «Голосовать».
    var marked by remember(message.id, mine) { mutableStateOf(mine.toSet()) }
    val onText = if (message.outgoing) colors.onAccent else colors.textPrimary
    Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xs)) {
        Text(poll.question, style = InlyDesktop.typography.style(InlyTextStyle.BODY_EMPHASIZED), color = onText)
        Text(
            text = DesktopStrings.pollKind(poll.anon, poll.closed, poll.multi),
            style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
            color = if (message.outgoing) colors.onAccent else colors.textSecondary,
        )
        val counts = poll.counts
        poll.options.forEachIndexed { index, option ->
            val share = if (poll.voters == 0) 0 else counts[index] * PERCENT / poll.voters
            val chosen = index in mine || (poll.multi && index in marked)
            PollOption(
                text = option,
                share = share.takeIf { results },
                chosen = chosen,
                onClick = if (!canVote) {
                    null
                } else {
                    {
                        if (poll.multi) marked = if (index in marked) marked - index else marked + index else onVote(listOf(index))
                    }
                },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs)) {
            Text(
                text = DesktopStrings.pollVotes(poll.voters),
                style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                color = if (message.outgoing) colors.onAccent else colors.textSecondary,
            )
            if (canVote && poll.multi && marked != mine.toSet()) {
                TextButton(onClick = { onVote(marked.sorted()) }) { Text(DesktopStrings.pollVote, color = onText) }
            }
            if (canVote && mine.isNotEmpty()) {
                TextButton(onClick = { onVote(emptyList()) }) { Text(DesktopStrings.pollRetract, color = onText) }
            }
            if (canVote && message.outgoing) {
                TextButton(onClick = onClose) { Text(DesktopStrings.pollClose, color = onText) }
            }
        }
    }
}

/** Вариант: непрозрачная карточка кита, при [share] — полоса доли и проценты; [chosen] — «мой» (✓). */
@Composable
private fun PollOption(text: String, share: Int?, chosen: Boolean, onClick: (() -> Unit)?) {
    val colors = InlyDesktop.colors
    val shape = RoundedCornerShape(InlyRadius.stripe)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceCard, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        if (share != null && share > 0) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .fillMaxWidth(share / PERCENT.toFloat())
                    .background(colors.accent.copy(alpha = InlyOpacity.chipFill), shape),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = InlySpacing.s, vertical = InlySpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = (if (chosen) "✓ " else "") + text,
                style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (share != null) {
                Text("$share%", style = InlyDesktop.typography.style(InlyTextStyle.CAPTION), color = colors.textSecondary)
            }
        }
    }
}
