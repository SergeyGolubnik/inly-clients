/*
 * ChatPollVotersSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: лист «Голоса» (C-0070): вопрос опроса и по каждому варианту имена проголосовавших; у варианта без голосов
 * подпись «Пока нет голосов».
 * Зачем: в неанонимном опросе видно, кто как голосовал, — открывается касанием числа голосов; в анонимном листа нет
 * вовсе (ADR-077 п.4), поэтому имена приходят готовыми из контроллера.
 * Связи: ChatUiState.PollVotersUi, ChatPolls.onPollVoters; кит — InlyBottomSheet, InlyText, InlyHintText.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ChatUiState
import kotlinx.collections.immutable.persistentListOf

/**
 * Лист «Голоса»: варианты опроса [voters] с именами; [onDismiss] закрывает лист.
 */
@Composable
internal fun ChatPollVotersSheet(
    voters: ChatUiState.PollVotersUi,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlyBottomSheet(
        title = stringResource(R.string.chat_poll_voters_title),
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        // Вопрос опроса над вариантами: по нему понятно, о чём голоса.
        InlyHintText(text = voters.question)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
        ) {
            voters.options.forEach { option -> VotersOption(option) }
        }
    }
}

/** Вариант с именами: название варианта полужирным, под ним имена по строке. */
@Composable
private fun VotersOption(option: ChatUiState.PollVotersOption) {
    Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
        InlyText(text = option.text, style = InlyTheme.typography.footnoteEmphasized)
        if (option.names.isEmpty()) {
            // За вариант никто не голосовал: подпись вместо пустого места.
            InlyHintText(text = stringResource(R.string.chat_poll_no_votes))
        } else {
            option.names.forEach { name -> InlyText(text = name.resolve(), style = InlyTheme.typography.footnote) }
        }
    }
}

@InlyPreviews
@Composable
private fun ChatPollVotersSheetPreview() {
    // Варианты листа: у первого два имени, у второго — ни одного.
    val options = persistentListOf(
        ChatUiState.PollVotersOption(
            text = stringResource(R.string.chat_poll_option_hint, 1),
            names = persistentListOf(UiText.Res(R.string.chat_you), UiText.Res(R.string.groups_member_unknown)),
        ),
        ChatUiState.PollVotersOption(text = stringResource(R.string.chat_poll_option_hint, 2)),
    )
    InlyPreviewSurface {
        ChatPollVotersSheet(
            voters = ChatUiState.PollVotersUi(
                question = stringResource(R.string.chat_poll_question_hint),
                options = options,
            ),
            onDismiss = {},
        )
    }
}
