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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyLargeButton
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.features.communication.preview.ChatPreviewData

/** Масштаб шрифта, до которого две кнопки помещаются в ряд. */
private const val SIDE_BY_SIDE_FONT = 1.3f

/** Сколько кнопок помещается в ряд без переноса слов. */
private const val TOOLS_IN_ROW = 2

/** Во время набора оставляем место переписке. Для групп используем ровно те же допуски, что и в меню. */
@Composable
internal fun SimpleChatBar(
    state: ChatUiState,
    actions: ChatHeaderActions,
    modifier: Modifier = Modifier,
) {
    // Ключ привязан к показанному выбору фраз. Смена адресата закрывает лист.
    val target = state.arrivalTarget
    var choosing by remember(target) { mutableStateOf(false) }
    if (target == null && !state.canShop) return
    Column(
        modifier = modifier.fillMaxWidth().padding(InlySpacing.s),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        if (target != null) {
            InlyLargeButton(
                title = stringResource(R.string.chat_arrival_home),
                onClick = { choosing = true },
                icon = InlyIcon.HOME,
            )
        }
        if (state.canShop) GroupTools(actions)
    }
    if (choosing && target != null) {
        ChatArrivalSheet(target, state.header.name.resolve(), actions) { choosing = false }
    }
}

/** Покупки и календарь рядом, альбомы ниже, а при крупном шрифте друг под другом, чтобы слова не рвались. */
@Composable
private fun GroupTools(actions: ChatHeaderActions) {
    // Подпись и действие каждой кнопки.
    val tools = listOf(
        stringResource(R.string.chat_shopping_title) to actions.onShopping,
        stringResource(R.string.chat_calendar_title) to actions.onCalendar,
        stringResource(R.string.chat_albums_title) to actions.onAlbums,
    )
    if (LocalDensity.current.fontScale > SIDE_BY_SIDE_FONT) {
        tools.forEach { (title, onClick) -> InlyLargeButton(title = title, onClick = onClick) }
    } else {
        tools.chunked(TOOLS_IN_ROW).forEach { row ->
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
            ) {
                row.forEach { (title, onClick) ->
                    InlyLargeButton(title = title, onClick = onClick, modifier = Modifier.weight(1f).fillMaxHeight())
                }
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
        )
    }
}
