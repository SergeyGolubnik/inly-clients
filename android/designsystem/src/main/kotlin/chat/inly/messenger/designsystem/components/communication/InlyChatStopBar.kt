/*
 * InlyChatStopBar.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: полоса над полем ввода, пока Inly отвечает: подпись («думает…», «ищет в интернете…») и кнопка
 * «Остановить».
 * Зачем: «Остановить» обрывает поток, и сервер списывает только полученное (ADR-0038 iOS); человек видит, что ответ
 * идёт, и может прекратить его, не дожидаясь конца.
 * Связи: используют экран чата Inly; аналог на iOS — InlyChatStopBar.swift.
 */
package chat.inly.messenger.designsystem.components.communication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import chat.inly.messenger.designsystem.components.buttons.InlySecondaryButton
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Полоса «Inly отвечает»: [status] — что делает сервер, [stopTitle] — подпись кнопки, [onStop] — остановить. */
@Composable
public fun InlyChatStopBar(status: String, stopTitle: String, onStop: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = InlySpacing.l, vertical = InlySpacing.s),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyText(text = status, style = InlyTheme.typography.footnote, color = InlyTheme.colors.textSecondary)
        InlySecondaryButton(title = stopTitle, onClick = onStop, icon = InlyIcon.STOP)
    }
}

@InlyPreviews
@Composable
private fun InlyChatStopBarPreview() {
    InlyPreviewSurface {
        InlyChatStopBar(status = "searching the web…", stopTitle = "Stop", onStop = {})
    }
}
