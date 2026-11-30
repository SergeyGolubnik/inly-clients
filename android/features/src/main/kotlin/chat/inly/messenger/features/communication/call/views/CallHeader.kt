/*
 * CallHeader.kt
 * Inly Android · Общение · Звонок · Вид
 *
 * Что делает: шапка звонка — аватар (фото или инициалы), имя собеседника и под ним таймер разговора или статус.
 * Зачем: на всех стадиях звонка собеседник выглядит одинаково; таймер всегда читается слева направо, в том числе в
 * арабском и иврите.
 * Связи: рисует CallScreen; кит — InlyAvatar, InlyText.
 */

package chat.inly.messenger.features.communication.call.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import chat.inly.messenger.designsystem.components.content.InlyAvatar
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.call.CallUiState
import chat.inly.messenger.features.communication.preview.CallPreviewData

/** Шапка звонка: аватар, имя, таймер или статус; при видео собеседника на весь экран — без аватара. */
@Composable
internal fun CallHeader(state: CallUiState, modifier: Modifier = Modifier) {
    // Видео собеседника уже на экране: аватар не нужен, остаются имя и таймер.
    val compact = state.video.showsRemote
    Column(
        modifier = modifier.fillMaxWidth().padding(top = if (compact) InlySpacing.m else InlySpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(InlySpacing.m),
    ) {
        if (!compact) InlyAvatar(initials = state.initials, size = InlySize.callAvatar, photo = state.photo)
        InlyText(
            text = state.name.resolve(),
            modifier = Modifier.semantics { heading() },
            style = InlyTheme.typography.screenTitle,
            textAlign = TextAlign.Center,
        )
        // Таймер или статус; цифры таймера — всегда слева направо.
        val line = state.elapsed ?: state.status?.resolve()
        // Направление строки: таймер слева направо, статус — по языку интерфейса.
        val direction = if (state.elapsed != null) LayoutDirection.Ltr else LocalLayoutDirection.current
        if (line != null) {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                InlyText(text = line, style = InlyTheme.typography.callout, color = InlyTheme.colors.textSecondary)
            }
        }
    }
}

@InlyPreviews
@Composable
private fun CallHeaderPreview() {
    InlyPreviewSurface {
        CallHeader(state = CallPreviewData.active)
        CallHeader(state = CallPreviewData.ringing)
    }
}
