/*
 * ChatScheduledBar.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: плашка над полем ввода «Запланировано: N» со значком календаря; касание открывает список отложенных.
 * Зачем: отложенные сообщения не стоят в ленте (ADR-076 п.7), поэтому их число видно над полем — иначе о них забывают,
 * а отправить их раньше срока или удалить можно только из списка.
 * Связи: ChatUiState.scheduled, ChatComposerView; кит — InlyCard, InlyText, InlyIconImage, InlyIcon.CALENDAR; аналог
 * на iOS — плашка запланированных в ContactChatView (C-0069 Ф5).
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Плашка отложенных: значок календаря и «Запланировано: [count]»; касание открывает список.
 */
@Composable
internal fun ChatScheduledBar(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    InlyCard(modifier = modifier.padding(horizontal = InlySpacing.s, vertical = InlySpacing.xs)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick),
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InlyIconImage(
                icon = InlyIcon.CALENDAR,
                contentDescription = null,
                tint = InlyTheme.colors.accent,
            )
            InlyText(text = stringResource(R.string.chat_scheduled_bar, count), maxLines = 1)
        }
    }
}

@InlyPreviews
@Composable
private fun ChatScheduledBarPreview() {
    InlyPreviewSurface {
        ChatScheduledBar(count = 2, onClick = {})
    }
}
