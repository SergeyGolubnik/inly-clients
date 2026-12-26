/*
 * InlyEventBubble.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: событие в ленте чата — звонок: значок, заголовок («Исходящий звонок», «Пропущенный»), подпись (время,
 * длительность) и метка («перевод»); в пузыре у своего края, с хвостиком у первого подряд.
 * Зачем: звонки с контактом идут в одной ленте с сообщениями (владелец 12.10, iOS).
 * Связи: InlyBubbleShape, InlyChip; рисует лента экрана чата. Аналог на iOS — InlyEventBubble.swift.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.labels.InlyChip
import chat.inly.messenger.designsystem.components.layout.inlyContrastBorder
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTone

/** Событие ленты. [badge] — метка справа от заголовка; [isMine] — своё; [showsTail] — хвостик. */
@Composable
public fun InlyEventBubble(
    icon: InlyIcon,
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    isMine: Boolean = false,
    showsTail: Boolean = true,
) {
    // Палитра темы.
    val colors = InlyTheme.colors
    val tail = InlySize.bubbleTail
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .background(
                    color = if (isMine) {
                        colors.accent.copy(alpha = InlyOpacity.bannerFill).compositeOver(colors.screenBackground)
                    } else {
                        colors.surfaceCard
                    },
                    shape = InlyBubbleShape(isMine = isMine, hasTail = showsTail),
                )
                .inlyContrastBorder(InlyBubbleShape(isMine = isMine, hasTail = showsTail))
                .padding(
                    start = InlySpacing.bannerPadding + if (isMine) 0.dp else tail,
                    end = InlySpacing.bannerPadding + if (isMine) tail else 0.dp,
                    top = InlySpacing.bannerPadding,
                    bottom = InlySpacing.bannerPadding,
                ),
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InlyIconImage(icon, contentDescription = null, tint = if (isMine) colors.accent else colors.textSecondary)
            Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InlyText(text = title, style = InlyTheme.typography.subheadlineEmphasized)
                    badge?.let { label -> InlyChip(title = label, tone = InlyTone.ACCENT) }
                }
                InlyHintText(text = detail)
            }
        }
    }
}

@InlyPreviews
@Composable
private fun InlyEventBubblePreview() {
    InlyPreviewSurface {
        InlyEventBubble(InlyIcon.CALL, "Outgoing call", "Yesterday, 21:40 · 3:05", isMine = true)
        InlyEventBubble(InlyIcon.CALL_END, "Missed call", "21:44", showsTail = false)
    }
}
