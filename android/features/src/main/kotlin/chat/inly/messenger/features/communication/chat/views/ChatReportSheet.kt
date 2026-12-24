/*
 * ChatReportSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: лист «Пожаловаться»: причины «Спам», «Оскорбление» и «Другое» и «Отмена».
 * Зачем: жалоба уходит владельцу и админам группы копией содержимого (ADR-024, ADR-071 п.6) — причина выбирается
 * явно, а закрытие смахиванием ничего не отправляет.
 * Связи: ChatUiState.reportTarget (лист открыт), ChatSheetActions; кит — InlyBottomSheet, InlyQuietButton;
 * причины — GroupsService.report.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.communication.groups.REASON_ABUSE
import chat.inly.messenger.features.communication.groups.REASON_SPAM

/** Причина жалобы «другое» в протоколе. */
private const val REASON_OTHER = "other"

/** Лист жалобы на выбранное сообщение (оно — в состоянии чата); причина уходит в [actions]. */
@Composable
internal fun ChatReportSheet(
    actions: ChatSheetActions,
    modifier: Modifier = Modifier,
) {
    InlyBottomSheet(
        title = stringResource(R.string.groups_report_title),
        onDismiss = actions.onDismissReport,
        modifier = modifier,
        scrolls = true,
    ) {
        ReasonButton(stringResource(R.string.groups_reason_spam), REASON_SPAM, actions)
        ReasonButton(stringResource(R.string.groups_reason_abuse), REASON_ABUSE, actions)
        ReasonButton(stringResource(R.string.groups_reason_other), REASON_OTHER, actions)
        InlyQuietButton(
            title = stringResource(R.string.common_action_cancel),
            onClick = actions.onDismissReport,
            fullWidth = true,
        )
    }
}

/** Пункт-причина [title]; нажатие отправляет жалобу с причиной [reason]. */
@Composable
private fun ReasonButton(title: String, reason: String, actions: ChatSheetActions) {
    InlyQuietButton(title = title, onClick = { actions.onReportReason(reason) }, fullWidth = true)
}

@InlyPreviews
@Composable
private fun ChatReportSheetPreview() {
    InlyTheme {
        ChatReportSheet(actions = ChatSheetActions())
    }
}
