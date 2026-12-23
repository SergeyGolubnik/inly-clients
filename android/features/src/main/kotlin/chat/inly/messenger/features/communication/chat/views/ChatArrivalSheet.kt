/*
 * ChatArrivalSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: лист отметок «Я дома», «Я доехал(а)»: адресат и крупные кнопки с фразами.
 * Зачем: отправка — второе осознанное нажатие и в меню, и в простом режиме (C-0121).
 * Связи: ChatHeaderView, SimpleChatBar, ChatArrival; кит — InlyBottomSheet, InlyLargeButton.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyLargeButton
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ArrivalChoice
import chat.inly.messenger.models.messages.ArrivalKind

/** Лист отметок для чата [target] с именем [name]; действие — в [actions]. */
@Composable
internal fun ChatArrivalSheet(target: String, name: String, actions: ChatHeaderActions, onDismiss: () -> Unit) {
    InlyBottomSheet(title = stringResource(R.string.chat_arrival_title), onDismiss = onDismiss) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.m),
        ) {
            InlyText(
                text = stringResource(R.string.chat_arrival_to, name),
                style = InlyTheme.typography.screenTitle,
            )
            InlyText(
                text = stringResource(R.string.chat_arrival_hint),
                style = InlyTheme.typography.body,
                color = InlyTheme.colors.textSecondary,
            )
            arrivalChoices().forEach { choice ->
                InlyLargeButton(
                    title = choice.phrase,
                    label = stringResource(R.string.chat_arrival_send, choice.phrase),
                    icon = arrivalIcon(choice.kind),
                    primary = true,
                    onClick = {
                        onDismiss()
                        actions.onArrival(target, choice)
                    },
                )
            }
            InlyLargeButton(title = stringResource(R.string.common_action_cancel), onClick = onDismiss)
        }
    }
}

/** Фразы на языке интерфейса; в языках без различия рода «доехал» одна. */
@Composable
private fun arrivalChoices(): List<ArrivalChoice> = listOf(
    ArrivalChoice(ArrivalKind.HOME, stringResource(R.string.chat_arrival_home)),
    ArrivalChoice(ArrivalKind.ARRIVED, stringResource(R.string.chat_arrival_arrived)),
    ArrivalChoice(ArrivalKind.ARRIVED, stringResource(R.string.chat_arrival_arrivedFemale)),
).distinct()

/** Значок вида отметки. */
internal fun arrivalIcon(kind: ArrivalKind): InlyIcon = when (kind) {
    ArrivalKind.HOME -> InlyIcon.HOME
    ArrivalKind.ARRIVED -> InlyIcon.PLACES
}

@InlyPreviews
@Composable
private fun ChatArrivalSheetPreview() {
    InlyPreviewSurface { ChatArrivalSheet("c", "Anna", ChatHeaderActions()) {} }
}
