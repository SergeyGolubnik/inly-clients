/*
 * ChatHeaderView.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: шапка чата с кнопками «позвонить» и «ещё» (поиск, «переводить входящие»); при поиске — поле поиска
 * вместо кнопок; под шапкой — плашка закреплённых сообщений (ChatPinnedBar, C-0056).
 * Зачем: собирает шапку из кита по ChatUiState; решений не принимает.
 * Связи: ChatUiState, ChatHeaderActions; кит — InlyChatTopBar, InlySearchField, InlyPinnedMessageBar, InlyDropdownMenu.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.communication.InlyChatTopBar
import chat.inly.messenger.designsystem.components.communication.InlySearchField
import chat.inly.messenger.designsystem.components.controls.InlyDropdownMenu
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.features.communication.preview.ChatPreviewData
import kotlinx.collections.immutable.persistentListOf

/** Шапка чата по состоянию [state]; действия уходят в [actions]. */
@Composable
internal fun ChatHeaderView(state: ChatUiState, actions: ChatHeaderActions, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (state.isSearching) {
            SearchRow(state.searchText.orEmpty(), actions)
        } else {
            InlyChatTopBar(
                title = state.header.name.resolve(),
                initials = state.header.initials,
                backLabel = stringResource(R.string.common_action_close),
                onBack = actions.onBack,
                onTitleClick = actions.onOpenContact,
                subtitle = state.header.subtitle?.resolve(),
                photo = state.header.photo,
                actions = {
                    if (state.canCall) {
                        InlyIconButton(
                            icon = InlyIcon.CALL,
                            contentDescription = stringResource(R.string.communication_chat_callLabel),
                            onClick = actions.onCall,
                        )
                    }
                    MoreMenu(actions)
                },
            )
        }
        if (state.pinned.isNotEmpty()) ChatPinnedBar(state.pinned, actions)
    }
}

/** Поле поиска и «Закрыть». */
@Composable
private fun SearchRow(text: String, actions: ChatHeaderActions) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = InlySpacing.s, vertical = InlySpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlySearchField(
            text = text,
            onTextChange = actions.onSearchText,
            prompt = stringResource(R.string.chat_search_prompt),
            clearLabel = stringResource(R.string.common_action_clear),
            modifier = Modifier.weight(1f),
            focusOnAppear = true,
        )
        InlyIconButton(
            icon = InlyIcon.CLOSE,
            contentDescription = stringResource(R.string.common_action_close),
            onClick = actions.onSearchClose,
        )
    }
}

/** Кнопка «ещё» и её меню: поиск. */
@Composable
private fun MoreMenu(actions: ChatHeaderActions) {
    // Меню открыто.
    var expanded by remember { mutableStateOf(false) }
    InlyIconButton(
        icon = InlyIcon.MORE,
        contentDescription = stringResource(R.string.chat_menu_more),
        onClick = { expanded = true },
    )
    // Закрывает меню перед действием.
    val close = { expanded = false }
    InlyDropdownMenu(
        expanded = expanded,
        onDismiss = close,
        items = contactItems(actions, close),
    )
}

/** Пункты меню чата с контактом: поиск. */
@Composable
private fun contactItems(actions: ChatHeaderActions, close: () -> Unit) = persistentListOf(
    InlyMenuItem(
        title = stringResource(R.string.chat_search_action),
        onClick = {
            close()
            actions.onSearchOpen()
        },
    ),
)

@InlyPreviews
@Composable
private fun ChatHeaderViewPreview() {
    InlyPreviewSurface {
        ChatHeaderView(state = ChatPreviewData.state, actions = ChatHeaderActions())
    }
}
