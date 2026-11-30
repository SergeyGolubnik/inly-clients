/*
 * InlyCallSubtitles.kt
 * Inly Android · Кит «Sova» · Компоненты · Звонок
 *
 * Что делает: список субтитров переводного звонка — пузыри «Вы» и «Собеседник», новая строка прокручивает список вниз;
 * реплика на арабском или иврите идёт справа налево.
 * Зачем: перевод звучит и пишется; на экране звонка видно, что сказано и что переведено (план «Общение», §4.3).
 * Связи: строки подаёт CallActiveView (features/communication); пузырь — InlyMessageBubble; аналог iOS —
 * CallSubtitlesView.
 */

package chat.inly.messenger.designsystem.components.call

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import chat.inly.messenger.designsystem.components.communication.InlyMessageBubble
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlySpacing
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Список субтитров [lines]; последняя строка всегда на виду. */
@Composable
public fun InlyCallSubtitles(lines: ImmutableList<InlySubtitleLine>, modifier: Modifier = Modifier) {
    // Состояние прокрутки: новая строка прокручивает список к концу.
    val listState = rememberLazyListState()
    LaunchedEffect(lines.size, lines.lastOrNull()?.text) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.lastIndex)
    }
    LazyColumn(
        modifier = modifier,
        state = listState,
        verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        items(lines, key = { it.id }) { line ->
            InlyMessageBubble(text = line.text, meta = line.speaker, isMine = line.isMine, showsTail = false)
        }
    }
}

@InlyPreviews
@Composable
private fun InlyCallSubtitlesPreview() {
    InlyPreviewSurface {
        InlyCallSubtitles(
            lines = persistentListOf(
                InlySubtitleLine(0, "You", "Hello, how are you?", isMine = true),
                InlySubtitleLine(1, "Anna", "Hola, muy bien. ¿Y tú?", isMine = false),
                InlySubtitleLine(2, "Anna", "مرحبا، كيف حالك؟", isMine = false),
            ),
        )
    }
}
