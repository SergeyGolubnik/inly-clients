/*
 * ChatSendSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: лист «Отправить» для готового вложения: название и размер, подпись, у фото — переключатель «HD»,
 * кнопка «Отправить».
 * Зачем: файл уже подготовлен и лежит в папке вложений; пользователь решает, отправлять ли его и с какой подписью.
 * Связи: ChatUiState.Pending, ChatSheetActions; кит — InlyBottomSheet, InlyTextField, InlySwitchRow.
 */

package chat.inly.messenger.features.communication.chat.views

import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.controls.InlyTextField
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.models.messages.AttachmentKind

/** Лист «Отправить» для [pending]; ответы уходят в [actions]. */
@Composable
internal fun ChatSendSheet(pending: ChatUiState.Pending, actions: ChatSheetActions, modifier: Modifier = Modifier) {
    // Подпись и «HD»; переживают поворот экрана.
    var caption by rememberSaveable { mutableStateOf("") }
    var hd by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    InlyBottomSheet(
        title = pending.title.resolve(),
        onDismiss = actions.onCancelPending,
        modifier = modifier,
        scrolls = true,
    ) {
        InlyHintText(text = Formatter.formatShortFileSize(context, pending.detailBytes))
        InlyTextField(
            value = caption,
            onValueChange = { caption = it },
            placeholder = stringResource(R.string.chat_attach_captionPrompt),
        )
        if (pending.canHd) {
            InlySwitchRow(title = stringResource(R.string.chat_attach_hd), checked = hd, onCheckedChange = { hd = it })
        }
        InlyPrimaryButton(
            title = stringResource(R.string.chat_composer_send),
            onClick = { actions.onSendPending(caption, hd) },
        )
    }
}

@InlyPreviews
@Composable
private fun ChatSendSheetPreview() {
    InlyTheme {
        ChatSendSheet(
            pending = ChatUiState.Pending(
                kind = AttachmentKind.IMAGE,
                fileName = "photo.jpg",
                title = chat.inly.messenger.core.l10n.UiText.Res(R.string.chat_attach_kindPhoto),
                detailBytes = 1_200_000,
                canHd = true,
            ),
            actions = ChatSheetActions(),
        )
    }
}
