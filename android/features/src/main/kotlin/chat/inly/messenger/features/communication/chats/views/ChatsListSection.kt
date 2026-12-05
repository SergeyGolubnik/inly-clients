/*
 * ChatsListSection.kt
 * Inly Android · Общение · Чаты · Вид
 *
 * Что делает: показывает контакты «Чатов» карточкой со строками людей; нажатие открывает карточку контакта;
 * у группы с непрочитанным упоминанием меня — значок «@» (C-0052).
 * Зачем: список контактов вместо пустого состояния, когда контакты есть (блок D паритета).
 * Связи: рисует ChatsScreen; строка — InlyContactRow из кита; данные — ChatRow.
 */

package chat.inly.messenger.features.communication.chats.views

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyContactRow
import chat.inly.messenger.designsystem.components.controls.InlyDropdownMenu
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.communication.model.ChatRow
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData
import chat.inly.messenger.models.groups.GroupChat
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** Карточка со строками контактов [rows]; [onOpen] получает id нажатого контакта. */
@Composable
internal fun ChatsListSection(
    rows: ImmutableList<ChatRow>,
    onOpen: (String) -> Unit,
    onTogglePin: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
    onToggleMute: (String) -> Unit = {},
    onToggleArchive: (String) -> Unit = {},
    onDelete: (String) -> Unit = {},
) {
    // Чат, у которого открыто меню закрепа.
    var menuFor by remember { mutableStateOf<String?>(null) }
    InlyCard(modifier = modifier) {
        Column {
            rows.forEach { row ->
                Box {
                    InlyContactRow(
                        title = row.title.resolve(),
                        subtitle = row.subtitle?.resolve().orEmpty(),
                        initials = row.initials,
                        photo = row.photo,
                        onClick = { onOpen(row.id) },
                        time = row.time?.resolve(),
                        unread = row.unread,
                        isPinned = row.isPinned,
                        isMuted = row.isMuted,
                        mention = if (row.hasMention) MENTION_SIGN else null,
                        mentionLabel = if (row.hasMention) stringResource(R.string.chats_mention_badge) else null,
                        onLongClick = { menuFor = row.id },
                    )
                    InlyDropdownMenu(
                        expanded = menuFor == row.id,
                        onDismiss = { menuFor = null },
                        items = menuItems(
                            row = row,
                            actions = ChatMenuActions(onTogglePin, onToggleMute, onToggleArchive, onDelete),
                            close = { menuFor = null },
                        ),
                    )
                }
            }
        }
    }
}

/** Знак значка упоминания меня: «собака» перед именем (C-0052). */
private const val MENTION_SIGN: String = "@"

/** Пункты меню чата [row]; каждое действие сперва закрывает меню через [close]. */
@Composable
private fun menuItems(row: ChatRow, actions: ChatMenuActions, close: () -> Unit): ImmutableList<InlyMenuItem> {
    // Подписи пунктов на текущем языке.
    val pin = stringResource(if (row.isPinned) R.string.chat_list_unpin else R.string.chat_list_pin)
    val mute = stringResource(if (row.isMuted) R.string.chat_list_unmute else R.string.chat_list_mute)
    val archive = stringResource(if (row.isArchived) R.string.chat_list_unarchive else R.string.chat_list_archive)
    val delete = stringResource(R.string.chat_list_delete)
    // Каждое действие сначала закрывает меню.
    val run = { action: (String) -> Unit ->
        {
            action(row.id)
            close()
        }
    }
    // Группа: «Удалить чат» не показывается — из группы выходят в «Инфо о группе» (C-0051).
    val canDelete = !GroupChat.isGroup(row.id)
    return listOfNotNull(
        // Закреп — только в основном списке: из архива не закрепляют.
        actions.togglePin?.let { toggle -> InlyMenuItem(title = pin, onClick = run(toggle)) },
        InlyMenuItem(title = mute, onClick = run(actions.toggleMute)),
        InlyMenuItem(title = archive, onClick = run(actions.toggleArchive)),
        if (canDelete) InlyMenuItem(title = delete, onClick = run(actions.delete)) else null,
    ).toImmutableList()
}

@InlyPreviews
@Composable
private fun ChatsListSectionPreview() {
    InlyTheme {
        ChatsListSection(rows = CommunicationPreviewData.chats.rows, onOpen = {}, onTogglePin = {})
    }
}
