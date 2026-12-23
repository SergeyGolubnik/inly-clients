/*
 * ChatAlbumsSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: список общих альбомов группы, создание, удаление и переход к фото.
 * Зачем: семья собирает фото из переписки в одном месте, не загружая их второй раз (ADR-107).
 * Связи: AlbumsUi, ChatAlbums, ChatAlbumPage; кит — InlyBottomSheet, InlyInputDialog, InlyConfirmDialog.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButtonStyle
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.content.InlyInputDialog
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.features.communication.chat.AlbumsUi
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.features.communication.chat.ChatViewModel
import chat.inly.messenger.models.albums.Album
import chat.inly.messenger.models.albums.AlbumChange
import chat.inly.messenger.models.albums.AlbumPhoto
import chat.inly.messenger.models.albums.GroupAlbums
import java.io.File

/** Предел высоты списка до прокрутки. */
private const val VISIBLE_ROWS = 6

/**
 * Действия листа альбомов.
 *
 * @property change отправить изменения.
 * @property show открыть или скачать фото.
 * @property share открыть альбомы новым участникам.
 * @property retry повторить неотправленное.
 * @property dismiss закрыть лист.
 * @property fileOf файл вложения по имени.
 */
internal data class AlbumActions(
    val change: (List<AlbumChange>) -> Unit = {},
    val show: (AlbumPhoto) -> Unit = {},
    val share: () -> Unit = {},
    val retry: () -> Unit = {},
    val dismiss: () -> Unit = {},
    val fileOf: (String) -> File? = { null },
)

/** Выбранный альбом принадлежит открытому чату, даже при переходе из уведомления. */
@Composable
internal fun ChatAlbumsHost(viewModel: ChatViewModel, state: ChatUiState) {
    val albums = state.albums ?: return
    key(viewModel.contactId) {
        val actions = remember(viewModel) {
            AlbumActions(
                viewModel.albums::change,
                viewModel.albums::show,
                viewModel.albums::share,
                viewModel.albums::retry,
                viewModel.albums::dismiss,
                ChatRequestResults.of(viewModel).fileOf,
            )
        }
        ChatAlbumsSheet(albums, actions, hasTimer = state.disappearTimer > 0)
    }
}

/** Лист альбомов: список или один открытый альбом. */
@Composable
internal fun ChatAlbumsSheet(
    state: AlbumsUi,
    actions: AlbumActions,
    hasTimer: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // Альбом, удалённый на другом устройстве, закрывается сам.
    var openId by remember { mutableStateOf<String?>(null) }
    val album = state.albums.albums.firstOrNull { it.id == openId }
    InlyBottomSheet(
        title = album?.name ?: stringResource(R.string.chat_albums_title),
        onDismiss = actions.dismiss,
        modifier = modifier,
    ) {
        AlbumNotices(state, hasTimer, actions)
        if (album == null) {
            AlbumList(state.albums.albums, actions.change) { openId = it }
        } else {
            BackHandler { openId = null }
            ChatAlbumPage(album, state.photos, actions) { openId = null }
        }
    }
}

/** Таймер чата, ожидание отправки и новые участники. */
@Composable
private fun AlbumNotices(state: AlbumsUi, hasTimer: Boolean, actions: AlbumActions) {
    if (hasTimer) InlyHintText(text = stringResource(R.string.chat_albums_timer))
    if (state.albums.pending) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // До подтверждённого отказа отображаем обычную отправку.
            val retry = state.albums.failedIds.isNotEmpty()
            val status = if (retry) R.string.chat_shopping_pending else R.string.chat_status_sending
            InlyHintText(text = stringResource(status), modifier = Modifier.weight(1f))
            if (retry) InlyQuietButton(title = stringResource(R.string.communication_action_retry), actions.retry)
        }
    } else if (state.canShare) {
        InlyHintText(text = stringResource(R.string.chat_albums_share_hint))
        InlyQuietButton(title = stringResource(R.string.chat_albums_share), onClick = actions.share)
    }
}

/** Альбомы и кнопка нового. */
@Composable
private fun ColumnScope.AlbumList(
    albums: List<Album>,
    onChange: (List<AlbumChange>) -> Unit,
    onOpen: (String) -> Unit,
) {
    var naming by remember { mutableStateOf(false) }
    // Подтверждение относится к альбому, а не к месту в списке.
    var deletingId by remember { mutableStateOf<String?>(null) }
    if (albums.isEmpty()) InlyHintText(text = stringResource(R.string.chat_albums_empty))
    LazyColumn(modifier = Modifier.weight(1f, fill = false).heightIn(max = InlySize.contactRow * VISIBLE_ROWS)) {
        items(albums, key = { it.id }) { album ->
            AlbumRow(album, onOpen = { onOpen(album.id) }, onDelete = { deletingId = album.id })
        }
    }
    InlyPrimaryButton(
        title = stringResource(R.string.chat_albums_create),
        onClick = { naming = true },
        modifier = Modifier.fillMaxWidth(),
    )
    if (naming) {
        AlbumNameDialog(initial = "", onDismiss = { naming = false }) { name ->
            naming = false
            val change = AlbumChange.create(name)
            onChange(listOf(change))
            onOpen(change.id)
        }
    }
    albums.firstOrNull { it.id == deletingId }?.let { album ->
        InlyConfirmDialog(
            title = stringResource(R.string.chat_albums_remove),
            message = stringResource(R.string.chat_albums_remove_message, album.name),
            confirmTitle = stringResource(R.string.common_action_delete),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = {
                deletingId = null
                onChange(listOf(album.remove()))
            },
            onDismiss = { deletingId = null },
            destructive = true,
        )
    }
}

/** Название и число фото. */
@Composable
private fun AlbumRow(album: Album, onOpen: () -> Unit, onDelete: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = InlySize.contactRow)
                .clickable(role = Role.Button, onClick = onOpen),
            verticalArrangement = Arrangement.Center,
        ) {
            InlyText(text = album.name)
            InlyHintText(text = pluralStringResource(R.plurals.chat_albums_count, album.photos.size, album.photos.size))
        }
        InlyIconButton(
            icon = InlyIcon.DELETE,
            contentDescription = stringResource(R.string.chat_shopping_remove_label, album.name),
            onClick = onDelete,
            style = InlyIconButtonStyle.MUTED,
        )
    }
}

/** Ввод названия; пустое и слишком длинное не принимаются. */
@Composable
internal fun AlbumNameDialog(initial: String, onDismiss: () -> Unit, onName: (String) -> Unit) {
    InlyInputDialog(
        title = stringResource(R.string.chat_albums_name),
        footnote = stringResource(R.string.chat_albums_name_hint),
        placeholder = stringResource(R.string.chat_albums_name_example),
        initial = initial,
        confirmTitle = stringResource(R.string.contact_name_save),
        dismissTitle = stringResource(R.string.common_action_cancel),
        onConfirm = { text ->
            val name = text.trim().take(AlbumChange.MAX_NAME).trim()
            if (name.isEmpty()) onDismiss() else onName(name)
        },
        onDismiss = onDismiss,
    )
}

@InlyPreviews
@Composable
private fun ChatAlbumsSheetPreview() {
    InlyPreviewSurface {
        ChatAlbumsSheet(
            state = AlbumsUi(GroupAlbums(listOf(Album("a", "Дача", emptyList(), 1)), false, emptyList())),
            actions = AlbumActions(),
        )
    }
}
