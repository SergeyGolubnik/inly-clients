/*
 * ChatsArchiveSection.kt
 * Inly Android · Общение · Чаты · Вид
 *
 * Что делает: раздел «Архив» под списком «Чатов»: строка «Архив · N» раскрывает и сворачивает убранные чаты; чаты — те
 * же строки, что в основном списке (меню «Из архива», «Без звука», «Удалить»).
 * Зачем: архив «как в WhatsApp» (iOS 2.0, Ф9c): убранные чаты не мешают, но под рукой; хранится только на телефоне.
 * Связи: рисует ChatsScreen; пользуется ChatsListSection и InlyFormLinkRow из кита; данные — ChatsUiState.archived.
 */

package chat.inly.messenger.features.communication.chats.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.model.ChatRow
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData
import kotlinx.collections.immutable.ImmutableList

/** Раздел «Архив» с чатами [rows]; свёрнут, пока пользователь его не раскрыл. */
@Composable
internal fun ChatsArchiveSection(
    rows: ImmutableList<ChatRow>,
    onOpen: (String) -> Unit,
    onToggleMute: (String) -> Unit,
    onToggleArchive: (String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Раздел раскрыт; переживает поворот экрана.
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyCard {
            InlyFormLinkRow(
                title = stringResource(R.string.chat_list_archiveTitle) + " · " + rows.size,
                icon = InlyIcon.ARCHIVE,
                onClick = { expanded = !expanded },
            )
        }
        if (expanded) {
            ChatsListSection(
                rows = rows,
                onOpen = onOpen,
                onTogglePin = null,
                onToggleMute = onToggleMute,
                onToggleArchive = onToggleArchive,
                onDelete = onDelete,
            )
        }
    }
}

@InlyPreviews
@Composable
private fun ChatsArchiveSectionPreview() {
    InlyTheme {
        ChatsArchiveSection(
            rows = CommunicationPreviewData.chats.rows,
            onOpen = {},
            onToggleMute = {},
            onToggleArchive = {},
            onDelete = {},
        )
    }
}
