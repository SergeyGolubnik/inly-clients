/*
 * SimpleChatBar.kt
 * Inly Android · Общение · Чат
 *
 * Что делает: выносит «Я дома» и «Покупки» из меню на видное место в простом режиме.
 * Зачем: по первой кнопке только выбираем фразу, отправка требует отдельного осознанного действия.
 * Связи: ChatHeaderView, ChatArrival, ChatShopping, InlyBottomSheet.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyLargeButton
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.features.communication.preview.ChatPreviewData

/** Во время набора оставляем место переписке. Для групп используем ровно те же допуски, что и в меню. */
@Composable
internal fun SimpleChatBar(
    state: ChatUiState,
    actions: ChatHeaderActions,
    phrases: List<String>,
    modifier: Modifier = Modifier,
) {
    // Ключ привязан к показанному выбору фраз. Смена адресата закрывает лист.
    val target = state.arrivalTarget
    var choosing by remember(target) { mutableStateOf(false) }
    if (target == null && !state.canShop) return
    Row(
        modifier = modifier.fillMaxWidth().padding(InlySpacing.s).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        if (target != null) {
            InlyLargeButton(
                title = stringResource(R.string.chat_arrival_home),
                onClick = { choosing = true },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        if (state.canShop) {
            InlyLargeButton(
                title = stringResource(R.string.chat_shopping_title),
                onClick = actions.onShopping,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
    if (choosing && target != null) {
        InlyBottomSheet(title = stringResource(R.string.chat_arrival_home), onDismiss = { choosing = false }) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(InlySpacing.m),
            ) {
                InlyText(text = state.header.name.resolve())
                phrases.forEach { phrase ->
                    InlyLargeButton(
                        title = stringResource(R.string.chat_arrival_send, phrase),
                        onClick = {
                            choosing = false
                            actions.onArrival(target, phrase)
                        },
                    )
                }
                InlyLargeButton(title = stringResource(R.string.common_action_cancel), onClick = { choosing = false })
            }
        }
    }
}

@InlyPreviews
@Composable
private fun SimpleChatBarPreview() {
    InlyPreviewSurface {
        SimpleChatBar(
            state = ChatPreviewData.state.copy(arrivalTarget = "g:g1", canShop = true),
            actions = ChatHeaderActions(),
            phrases = listOf(stringResource(R.string.chat_arrival_home)),
        )
    }
}
