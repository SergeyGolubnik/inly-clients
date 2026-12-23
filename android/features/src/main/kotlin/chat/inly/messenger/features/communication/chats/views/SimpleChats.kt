/*
 * SimpleChats.kt
 * Inly Android · Общение · Простой режим
 *
 * Что делает: показывает крупные карточки чатов и выбор избранных. Звонок запускает только отдельная кнопка.
 * Зачем: близкие на одном экране, без долгих нажатий и случайного вызова при открытии чата.
 * Связи: ChatsScreen, ChatsUiState, SimpleChatActions, InlyLargeButton.
 */

package chat.inly.messenger.features.communication.chats.views

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyLargeButton
import chat.inly.messenger.designsystem.components.content.InlyAvatar
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.layout.InlyScreenScaffold
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chats.ChatsSos
import chat.inly.messenger.features.communication.chats.ChatsUiState
import chat.inly.messenger.features.communication.model.ChatRow
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData
import chat.inly.messenger.models.groups.GroupChat

/** Два отдельных экрана прокрутки: переход к карточкам начинается с первой, даже после длинного выбора. */
@Composable
internal fun SimpleChats(
    state: ChatsUiState,
    canCall: Boolean,
    onOpen: (String) -> Unit,
    onCall: (String) -> Unit,
    onSelect: (String, Boolean) -> Unit,
    onShowAll: () -> Unit,
    onAdd: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    sos: ChatsSos? = null,
) {
    // Изменения выбора применяются сразу, «Назад» и «Готово» просто возвращают к карточкам.
    var editing by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = editing) { editing = false }
    if (editing) {
        FavoritePicker(state, onSelect, onDone = { editing = false }, modifier = modifier)
        return
    }
    InlyScreenScaffold(modifier = modifier, spacing = InlySpacing.l) {
        SimpleTitle(stringResource(R.string.simple_favorites))
        sos?.let { ChatsSosButton(it) }
        if (state.favorites.isEmpty() && state.isLoaded) {
            // Без подходящих чатов сначала предлагаем добавить контакт.
            val hint = if (state.choices.isEmpty()) R.string.simple_no_chats else R.string.simple_empty
            InlyText(text = stringResource(hint))
        }
        state.failure?.let {
            InlyText(text = it.resolve())
            InlyLargeButton(title = stringResource(R.string.communication_action_retry), onClick = onRetry)
        }
        if (state.choices.isEmpty() && state.isLoaded) {
            InlyLargeButton(title = stringResource(R.string.communication_action_addContact), onClick = onAdd)
        }
        if (state.choices.isNotEmpty() && state.favorites.isEmpty()) {
            InlyLargeButton(
                title = stringResource(R.string.simple_edit),
                icon = InlyIcon.RENAME,
                primary = true,
                onClick = { editing = true },
            )
        }
        InlyLargeButton(title = stringResource(R.string.simple_all), icon = InlyIcon.LIST, onClick = onShowAll)
        state.favorites.forEach { row ->
            key(row.id) { FavoriteCard(row, canCall, onOpen, onCall) }
        }
        if (state.favorites.isNotEmpty()) {
            InlyLargeButton(
                title = stringResource(R.string.simple_edit),
                icon = InlyIcon.RENAME,
                onClick = { editing = true },
            )
        }
    }
}

/** Для каждого адресата — одна переключаемая строка с системной семантикой состояния. */
@Composable
private fun FavoritePicker(
    state: ChatsUiState,
    onSelect: (String, Boolean) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier,
) {
    // Идентификаторы по текущему каталогу, независимо от позиции строки.
    val selected = state.favorites.mapTo(mutableSetOf()) { it.id }
    InlyScreenScaffold(modifier = modifier, spacing = InlySpacing.l) {
        SimpleTitle(stringResource(R.string.simple_edit))
        InlyLargeButton(title = stringResource(R.string.common_action_done), primary = true, onClick = onDone)
        if (state.choices.isEmpty()) {
            InlyText(text = stringResource(R.string.simple_no_chats))
        } else {
            InlyCard {
                state.choices.forEach { row ->
                    key(row.id) {
                        InlySwitchRow(
                            title = row.title.resolve(),
                            subtitle = if (GroupChat.isGroup(row.id)) {
                                stringResource(R.string.groups_chat_untitled)
                            } else {
                                null
                            },
                            checked = row.id in selected,
                            onCheckedChange = { onSelect(row.id, it) },
                        )
                    }
                }
            }
        }
    }
}

/** Имя и фото не звонят. Подпись каждой кнопки различает адресатов при навигации TalkBack по кнопкам. */
@Composable
private fun FavoriteCard(row: ChatRow, canCall: Boolean, onOpen: (String) -> Unit, onCall: (String) -> Unit) {
    // Актуальное локальное имя, включая метку из телефонной книги.
    val name = row.title.resolve()
    val group = GroupChat.isGroup(row.id)
    InlyCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
        ) {
            InlyAvatar(initials = row.initials, size = InlySize.avatarLarge, photo = row.photo)
            if (group) InlyText(text = stringResource(R.string.groups_chat_untitled))
            SimpleTitle(name, isName = true)
            if (row.unread > 0) InlyText(text = stringResource(R.string.simple_unread, row.unread))
        }
        if (!group) {
            InlyLargeButton(
                title = stringResource(R.string.call_setup_call),
                label = stringResource(R.string.simple_call_label, name),
                icon = InlyIcon.CALL,
                primary = true,
                onClick = { onCall(row.id) },
                enabled = canCall,
            )
        }
        InlyLargeButton(
            title = stringResource(R.string.simple_chat),
            label = stringResource(R.string.simple_chat_label, name),
            icon = InlyIcon.MESSAGE,
            primary = group,
            onClick = { onOpen(row.id) },
        )
    }
}

/** Имя можно дочитать даже на узком экране с увеличенным шрифтом. */
@Composable
private fun SimpleTitle(text: String, isName: Boolean = false) {
    // Балансируем строки в составных именах, избегая одиноких букв на последней строке.
    val style = if (isName) InlyTheme.typography.screenTitle else InlyTheme.typography.pageTitle
    InlyText(
        text = text,
        style = style.copy(lineBreak = LineBreak.Heading),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().semantics { heading() },
    )
}

@InlyPreviews
@Composable
private fun SimpleChatsPreview() {
    // В превью все контакты выбраны вручную.
    val sample = CommunicationPreviewData.chats
    InlyTheme {
        SimpleChats(
            state = sample.copy(choices = sample.rows, favorites = sample.rows),
            canCall = true,
            onOpen = {},
            onCall = {},
            onSelect = { _, _ -> },
            onShowAll = {},
            onAdd = {},
            onRetry = {},
        )
    }
}
