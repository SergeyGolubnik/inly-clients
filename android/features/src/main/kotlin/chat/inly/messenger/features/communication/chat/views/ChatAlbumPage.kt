/*
 * ChatAlbumPage.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: один альбом сеткой, выбор фото из чата и выбор фото, которые нужно убрать.
 * Зачем: добавление и изъятие выглядят одинаково: отметить крупные плитки и нажать кнопку.
 * Связи: ChatAlbumsSheet, Album, AlbumPhoto, ThumbnailDecoder.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.models.albums.Album
import chat.inly.messenger.models.albums.AlbumPhoto
import chat.inly.messenger.models.messages.AttachmentTransfer
import chat.inly.messenger.models.messages.ChatMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Сторона уменьшенного фото в плитке, пикселей. */
private const val TILE_SIDE = 360

/** Что делает касание плитки. */
private enum class AlbumMode {
    /** Смотреть. */
    VIEW,

    /** Отмечать фото чата для добавления. */
    ADD,

    /** Отмечать фото альбома, чтобы убрать. */
    DROP,
}

/** Альбом [album]; [photos] — фото чата; [onBack] возвращает к списку. */
@Composable
internal fun ColumnScope.ChatAlbumPage(
    album: Album,
    photos: List<ChatMessage>,
    actions: AlbumActions,
    onBack: () -> Unit,
) {
    var mode by remember(album.id) { mutableStateOf(AlbumMode.VIEW) }
    // Отметки переживают приход новых фото: храним id, а не места.
    var chosen by remember(album.id) { mutableStateOf(emptySet<String>()) }
    var naming by remember(album.id) { mutableStateOf(false) }
    val finish = {
        mode = AlbumMode.VIEW
        chosen = emptySet()
    }
    BackHandler(enabled = mode != AlbumMode.VIEW) { finish() }
    val present = album.photos.mapTo(mutableSetOf()) { it.messageId }
    val tiles = if (mode == AlbumMode.ADD) {
        photos.filter { it.id !in present }.map { AlbumPhoto(it.id, it.createdAt, it) }
    } else {
        album.photos
    }
    val ready = tiles.filter { it.messageId in chosen }.map { it.messageId }
    if (mode == AlbumMode.VIEW) AlbumTools(album, onBack, onRename = { naming = true }) { mode = AlbumMode.DROP }
    if (tiles.isEmpty()) {
        val empty = if (mode == AlbumMode.ADD) R.string.chat_albums_no_photos else R.string.chat_albums_photos_empty
        InlyHintText(text = stringResource(empty))
    } else {
        AlbumGrid(tiles, chosen.takeIf { mode != AlbumMode.VIEW }, actions.fileOf) { photo ->
            when {
                mode == AlbumMode.VIEW -> actions.show(photo)
                photo.messageId in chosen -> chosen -= photo.messageId
                else -> chosen += photo.messageId
            }
        }
    }
    if (mode == AlbumMode.VIEW) {
        InlyPrimaryButton(
            title = stringResource(R.string.chat_albums_add),
            onClick = { mode = AlbumMode.ADD },
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        SelectionButtons(mode == AlbumMode.ADD, ready.size, onCancel = finish) {
            actions.change(if (mode == AlbumMode.ADD) album.add(ready) else album.drop(ready))
            finish()
        }
    }
    if (naming) {
        AlbumNameDialog(initial = album.name, onDismiss = { naming = false }) { name ->
            naming = false
            album.rename(name)?.let { actions.change(listOf(it)) }
        }
    }
}

/** Назад к альбомам, название и изъятие. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlbumTools(album: Album, onBack: () -> Unit, onRename: () -> Unit, onDrop: () -> Unit) {
    // При крупном шрифте кнопки переносятся, а не обрезаются.
    FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        InlyQuietButton(title = stringResource(R.string.chat_albums_back), onClick = onBack)
        InlyQuietButton(title = stringResource(R.string.chat_albums_rename), onClick = onRename)
        if (album.photos.isNotEmpty()) {
            InlyQuietButton(title = stringResource(R.string.chat_albums_drop), onClick = onDrop)
        }
    }
}

/** Подтверждение выбора; пока ничего не отмечено, кнопка недоступна. */
@Composable
private fun SelectionButtons(adding: Boolean, count: Int, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val hint = if (adding) R.string.chat_albums_add_hint else R.string.chat_albums_drop_hint
    InlyHintText(text = stringResource(hint))
    InlyPrimaryButton(
        title = stringResource(if (adding) R.string.chat_albums_add_count else R.string.chat_albums_drop_count, count),
        onClick = onConfirm,
        modifier = Modifier.fillMaxWidth(),
        enabled = count > 0,
    )
    InlyQuietButton(title = stringResource(R.string.common_action_cancel), onClick = onCancel)
}

/** Сетка фото; [chosen] — отметки, `null` — режим просмотра. */
@Composable
private fun ColumnScope.AlbumGrid(
    tiles: List<AlbumPhoto>,
    chosen: Set<String>?,
    fileOf: (String) -> File?,
    onClick: (AlbumPhoto) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(InlySize.avatarLarge),
        modifier = Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = InlySize.qrScanner),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xs),
    ) {
        itemsIndexed(tiles, key = { _, photo -> photo.messageId }) { index, photo ->
            AlbumTile(photo, index + 1, chosen?.contains(photo.messageId), fileOf) { onClick(photo) }
        }
    }
}

/** Плитка: фото, загрузка или пустое место; [selected] — отметка, `null` — отметок нет. */
@Composable
private fun AlbumTile(
    photo: AlbumPhoto,
    number: Int,
    selected: Boolean?,
    fileOf: (String) -> File?,
    onClick: () -> Unit,
) {
    val colors = InlyTheme.colors
    val state = when {
        photo.localFile != null -> R.string.chat_albums_photo
        photo.canDownload -> R.string.chat_albums_photo_download
        else -> R.string.chat_albums_photo_missing
    }
    val label = stringResource(state, number)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(InlyRadius.card))
            .background(colors.surfaceCard)
            .clickable(role = if (selected == null) Role.Button else Role.Checkbox, onClick = onClick)
            .semantics {
                contentDescription = label
                if (selected != null) this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        val image = rememberTile(photo.localFile, fileOf)
        if (image != null) {
            Image(image, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            val loading = photo.source?.attachment?.transfer == AttachmentTransfer.DOWNLOADING
            val icon = when {
                loading -> InlyIcon.PHASE_THINKING
                photo.canDownload -> InlyIcon.REFRESH
                else -> InlyIcon.PHOTO
            }
            InlyIconImage(icon = icon, contentDescription = null, tint = colors.textSecondary)
        }
        if (selected == true) {
            Box(
                modifier = Modifier.align(Alignment.TopEnd).padding(InlySpacing.xs)
                    .clip(CircleShape).background(colors.accent),
            ) { InlyIconImage(icon = InlyIcon.CHECKMARK, contentDescription = null, tint = colors.onAccent) }
        }
    }
}

/** Уменьшенное фото, читается в фоне. */
@Composable
private fun rememberTile(name: String?, fileOf: (String) -> File?): ImageBitmap? =
    produceState<ImageBitmap?>(initialValue = null, name) {
        value = withContext(Dispatchers.IO) {
            name?.let(fileOf)?.takeIf(File::exists)?.let { ThumbnailDecoder.photo(it, TILE_SIDE)?.asImageBitmap() }
        }
    }.value

@InlyPreviews
@Composable
private fun AlbumTilePreview() {
    InlyPreviewSurface {
        AlbumTile(AlbumPhoto("p", 1, null), number = 1, selected = true, fileOf = { null }, onClick = {})
    }
}
