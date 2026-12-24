/*
 * ChatHeaderView.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: шапка чата с кнопками «позвонить» (у группы — звонок и видеозвонок, C-0071) и «ещё» (поиск,
 * «Исчезающие сообщения» — C-0068); при поиске — поле поиска вместо кнопок; у имени — значок таймера исчезающих;
 * под шапкой — плашка «Идёт звонок» (C-0071) и плашка закреплённых сообщений (C-0056).
 * Зачем: собирает шапку из кита по ChatUiState; решений не принимает.
 * Связи: ChatUiState, ChatHeaderActions; кит — InlyChatTopBar, InlySearchField, InlyPinnedMessageBar, InlyDropdownMenu.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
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
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.features.communication.chat.presentation.DisappearLabels
import chat.inly.messenger.features.communication.preview.ChatPreviewData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toPersistentList

/** Шапка чата по состоянию [state]; действия уходят в [actions]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatHeaderView(state: ChatUiState, actions: ChatHeaderActions, modifier: Modifier = Modifier) {
    // Шапка ровная: узор переписки не спорит с именем и кнопками.
    Column(modifier = modifier.fillMaxWidth().background(InlyTheme.colors.screenBackground)) {
        if (state.isSearching) {
            SearchRow(state.searchText.orEmpty(), actions)
        } else {
            // При вводе оставляем место для сообщений: компактная шапка без ряда быстрых действий.
            val expanded = state.simpleMode && !WindowInsets.isImeVisible
            InlyChatTopBar(
                wrapTitle = expanded,
                title = state.header.name.resolve() + if (state.header.disappearing) TIMER_MARK else "",
                initials = state.header.initials,
                backLabel = stringResource(R.string.common_action_close),
                onBack = actions.onBack,
                onTitleClick = actions.onOpenContact,
                subtitle = state.header.subtitle?.resolve(),
                photo = state.header.photo,
                actions = {
                    // Группа: звонок голосом и видео (C-0071); личный чат — одна кнопка, как раньше.
                    if (state.canGroupCall) {
                        InlyIconButton(
                            icon = InlyIcon.CALL,
                            contentDescription = stringResource(R.string.groupCall_incomingAndroid),
                            onClick = { actions.onGroupCall(false) },
                        )
                        InlyIconButton(
                            icon = InlyIcon.VIDEO,
                            contentDescription = stringResource(R.string.groupCall_incomingVideoAndroid),
                            onClick = { actions.onGroupCall(true) },
                        )
                    } else if (state.canCall) {
                        InlyIconButton(
                            icon = InlyIcon.CALL,
                            contentDescription = stringResource(R.string.communication_chat_callLabel),
                            onClick = actions.onCall,
                        )
                    }
                    MoreMenu(state = state, actions = actions)
                },
            )
            if (expanded) SimpleChatBar(state = state, actions = actions)
        }
        // Звонок в группе идёт: плашка «Идёт звонок · N» с «Войти» (C-0071).
        state.groupCallBanner?.let { banner -> ChatGroupCallBanner(banner = banner, onJoin = actions.onJoinGroupCall) }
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

/** Кнопка «ещё» и её меню: «Исчезающие сообщения» и поиск. */
@Composable
private fun MoreMenu(state: ChatUiState, actions: ChatHeaderActions) {
    // Меню открыто.
    var expanded by remember(actions) { mutableStateOf(false) }
    // Адресат открытого листа отметок; смена чата закрывает лист.
    var arrivalTo by remember(state.arrivalTarget) { mutableStateOf<String?>(null) }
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
        items = chatItems(state, actions, close) { arrivalTo = it },
    )
    arrivalTo?.let { target -> ChatArrivalSheet(target, state.header.name.resolve(), actions) { arrivalTo = null } }
}

/**
 * Пункты меню чата: «Исчезающие сообщения» с текущим сроком (только тому, кто вправе менять таймер) и поиск.
 */
@Composable
private fun chatItems(
    state: ChatUiState,
    actions: ChatHeaderActions,
    close: () -> Unit,
    onArrival: (String) -> Unit,
): ImmutableList<InlyMenuItem> =
    buildList {
        state.arrivalTarget?.let { target ->
            // Отправка только со второго шага: лист называет адресата (C-0121).
            add(
                InlyMenuItem(
                    title = stringResource(R.string.chat_arrival_home),
                    onClick = {
                        close()
                        onArrival(target)
                    },
                ),
            )
        }
        if (state.canShop) {
            add(InlyMenuItem(title = stringResource(R.string.chat_shopping_title), onClick = actions.onShopping))
            add(InlyMenuItem(title = stringResource(R.string.chat_calendar_title), onClick = actions.onCalendar))
            add(InlyMenuItem(title = stringResource(R.string.chat_albums_title), onClick = actions.onAlbums))
        }
        if (state.canChangeTimer) {
            add(
                InlyMenuItem(
                    title = disappearTitle(state.disappearTimer),
                    onClick = {
                        close()
                        actions.onDisappear()
                    },
                ),
            )
        }
        add(
            InlyMenuItem(
                title = stringResource(R.string.chat_search_action),
                onClick = {
                    close()
                    actions.onSearchOpen()
                },
            ),
        )
    }.toPersistentList()

/** Подпись пункта меню: «Исчезающие сообщения · 7 дней» — текущий срок чата (C-0068). */
@Composable
private fun disappearTitle(seconds: Int): String =
    stringResource(R.string.chat_disappear_title) + TITLE_SEPARATOR + DisappearLabels.label(seconds).resolve()

/** Значок у имени чата: таймер исчезающих включён (C-0068). */
private const val TIMER_MARK = " ⏱"

/** Разделитель названия пункта меню и текущего срока. */
private const val TITLE_SEPARATOR = " · "

@InlyPreviews
@Composable
private fun ChatHeaderViewPreview() {
    InlyPreviewSurface {
        ChatHeaderView(state = ChatPreviewData.state, actions = ChatHeaderActions())
    }
}
