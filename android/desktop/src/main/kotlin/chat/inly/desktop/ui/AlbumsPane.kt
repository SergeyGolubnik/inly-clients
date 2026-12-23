/*
 * AlbumsPane.kt
 * Inly Android · Десктоп · Чат
 *
 * Что делает: показывает альбомы группы в панели чата: список, сетку фото и выбор фото.
 * Зачем: на большом экране удобно собрать фото из переписки, не меняя черновик.
 * Связи: ChatPane, DesktopAlbums, GroupAlbums, DesktopStrings (C-0116, ADR-107).
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.desktop.InlyCheckmark
import chat.inly.messenger.designsystem.desktop.InlyLabel
import chat.inly.messenger.designsystem.desktop.InlyLineInput
import chat.inly.messenger.designsystem.desktop.InlyQuietAction
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.albums.Album
import chat.inly.messenger.models.albums.AlbumChange
import chat.inly.messenger.models.albums.AlbumPhoto
import chat.inly.messenger.models.albums.GroupAlbums
import chat.inly.messenger.models.messages.ChatMessage
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import org.jetbrains.skia.Image as SkiaImage

/** Меньшая сторона плитки в памяти, пиксели: хватает и на экране с двойной плотностью. */
private const val THUMB_SIDE = 320

/** Альбомы группы. [photos] — фото чата, [canShare] — есть новичок без фото, [opened] — альбом при открытии. */
@Composable
internal fun AlbumsPane(
    albums: GroupAlbums,
    photos: List<ChatMessage>,
    onChange: (List<AlbumChange>) -> Unit,
    onOpen: (AlbumPhoto) -> Unit,
    onRetry: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    canShare: Boolean = false,
    onShare: () -> Unit = {},
    disappearing: Boolean = false,
    opened: String? = null,
    fileOf: (String) -> File,
) {
    // Альбом, удалённый на другом устройстве, закрывается сам.
    var openId by remember { mutableStateOf(opened) }
    val album = albums.albums.find { it.id == openId }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.widthIn(max = InlySize.readableWidth).fillMaxWidth().padding(InlySpacing.l),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InlyLabel(
                    album?.name ?: DesktopStrings.albumsTitle,
                    modifier = Modifier.weight(1f),
                    color = InlyDesktop.colors.textPrimary,
                    style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE),
                )
                DesktopIconButton(DesktopIcon.CLOSE, DesktopStrings.close, onDismiss, InlyDesktop.colors.textSecondary)
            }
            AlbumNotices(albums, disappearing, canShare, onShare, onRetry)
            if (album == null) {
                AlbumList(albums.albums, onChange) { openId = it }
            } else {
                AlbumPage(album, photos, onChange, onOpen, fileOf) { openId = null }
            }
        }
    }
}

/** Таймер чата, очередь отправки и новые участники. */
@Composable
private fun AlbumNotices(
    albums: GroupAlbums,
    disappearing: Boolean,
    canShare: Boolean,
    onShare: () -> Unit,
    onRetry: (List<String>) -> Unit,
) {
    // Палитра текущей темы.
    val colors = InlyDesktop.colors
    if (disappearing) InlyLabel(DesktopStrings.albumsTimer, color = colors.textSecondary)
    if (albums.pending) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InlyLabel(DesktopStrings.shoppingPending, color = colors.textSecondary)
            if (albums.failedIds.isNotEmpty()) {
                InlyQuietAction(onClick = { onRetry(albums.failedIds) }) { InlyLabel(DesktopStrings.retry, color = colors.accent) }
            }
        }
    } else if (canShare) {
        InlyLabel(DesktopStrings.albumsShareHint, color = colors.textSecondary)
        InlyQuietAction(onClick = onShare) { InlyLabel(DesktopStrings.albumsShare, color = colors.accent) }
    }
}

/** Название альбома в строке; Enter и кнопка делают одно и то же. */
@Composable
private fun NameInput(initial: String, action: String, onCancel: (() -> Unit)? = null, onName: (String) -> Unit) {
    // Незаконченное название.
    var text by remember { mutableStateOf(initial) }
    fun submit() {
        if (text.isBlank()) return
        onName(text.trim())
        text = ""
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        InlyLineInput(
            value = text,
            onValueChange = { if (it.length <= AlbumChange.MAX_NAME) text = it },
            hint = DesktopStrings.albumsNameExample,
            modifier = Modifier.weight(1f).onPreviewKeyEvent {
                // Одна отправка на нажатие Enter.
                val enter = it.type == KeyEventType.KeyDown && it.key == Key.Enter
                if (enter) submit()
                enter
            },
        )
        InlyQuietAction(onClick = ::submit, enabled = text.isNotBlank()) {
            InlyLabel(action, color = if (text.isBlank()) InlyDesktop.colors.textSecondary else InlyDesktop.colors.accent)
        }
        if (onCancel != null) {
            InlyQuietAction(onClick = onCancel) { InlyLabel(DesktopStrings.cancel, color = InlyDesktop.colors.textSecondary) }
        }
    }
}

/** Создание и список альбомов. */
@Composable
private fun AlbumList(albums: List<Album>, onChange: (List<AlbumChange>) -> Unit, onOpen: (String) -> Unit) {
    // Альбом, ожидающий подтверждения удаления.
    var removing by remember { mutableStateOf<String?>(null) }
    // Палитра текущей темы.
    val colors = InlyDesktop.colors
    NameInput("", DesktopStrings.albumsCreate) { name ->
        val change = AlbumChange.create(name)
        onChange(listOf(change))
        onOpen(change.id)
    }
    if (albums.isEmpty()) InlyLabel(DesktopStrings.albumsEmpty, color = colors.textSecondary)
    LazyColumn {
        items(albums, key = { it.id }) { album ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.weight(1f).clickable(role = Role.Button) { onOpen(album.id) }.padding(vertical = InlySpacing.xs),
                ) {
                    InlyLabel(album.name, color = colors.textPrimary)
                    InlyLabel(
                        DesktopStrings.albumsCount(album.photos.size),
                        color = colors.textSecondary,
                        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                    )
                }
                InlyQuietAction(onClick = { removing = album.id }) { InlyLabel(DesktopStrings.shoppingRemove, color = colors.error) }
            }
            if (removing == album.id) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InlyLabel(DesktopStrings.shoppingConfirm, color = colors.textPrimary, modifier = Modifier.weight(1f))
                    InlyQuietAction(onClick = { removing = null }) { InlyLabel(DesktopStrings.cancel, color = colors.textSecondary) }
                    InlyQuietAction(onClick = { removing = null; onChange(listOf(album.remove())) }) {
                        InlyLabel(DesktopStrings.shoppingRemove, color = colors.error)
                    }
                }
            }
        }
    }
}

/** Что делает нажатие плитки. */
private enum class AlbumMode {
    /** Открыть. */
    VIEW,

    /** Отметить фото чата для добавления. */
    ADD,

    /** Отметить фото альбома, чтобы убрать. */
    DROP,

    /** Ввод нового названия. */
    RENAME,
}

/** Один альбом. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlbumPage(
    album: Album,
    photos: List<ChatMessage>,
    onChange: (List<AlbumChange>) -> Unit,
    onOpen: (AlbumPhoto) -> Unit,
    fileOf: (String) -> File,
    onBack: () -> Unit,
) {
    // Режим и отметки живут, пока открыт этот альбом.
    var mode by remember(album.id) { mutableStateOf(AlbumMode.VIEW) }
    var chosen by remember(album.id) { mutableStateOf(emptySet<String>()) }
    // Палитра текущей темы.
    val colors = InlyDesktop.colors
    val finish = {
        mode = AlbumMode.VIEW
        chosen = emptySet()
    }
    val selecting = mode == AlbumMode.ADD || mode == AlbumMode.DROP
    val present = album.photos.mapTo(mutableSetOf()) { it.messageId }
    val tiles = if (mode == AlbumMode.ADD) {
        photos.filter { it.id !in present }.map { AlbumPhoto(it.id, it.createdAt, it) }
    } else {
        album.photos
    }
    val ready = tiles.map { it.messageId }.filter { it in chosen }
    when (mode) {
        AlbumMode.VIEW -> FlowRow {
            InlyQuietAction(onClick = onBack) { InlyLabel(DesktopStrings.albumsBack, color = colors.accent) }
            InlyQuietAction(onClick = { mode = AlbumMode.ADD }) { InlyLabel(DesktopStrings.albumsAdd, color = colors.accent) }
            InlyQuietAction(onClick = { mode = AlbumMode.RENAME }) { InlyLabel(DesktopStrings.rename, color = colors.accent) }
            if (album.photos.isNotEmpty()) {
                InlyQuietAction(onClick = { mode = AlbumMode.DROP }) { InlyLabel(DesktopStrings.albumsDrop, color = colors.accent) }
            }
        }
        AlbumMode.RENAME -> NameInput(album.name, DesktopStrings.save, finish) { name ->
            album.rename(name)?.let { onChange(listOf(it)) }
            finish()
        }
        else -> {
            val adding = mode == AlbumMode.ADD
            InlyLabel(if (adding) DesktopStrings.albumsAddHint else DesktopStrings.albumsDropHint, color = colors.textSecondary)
            Row {
                InlyQuietAction(
                    onClick = {
                        onChange(if (adding) album.add(ready) else album.drop(ready))
                        finish()
                    },
                    enabled = ready.isNotEmpty(),
                ) {
                    InlyLabel(
                        if (adding) DesktopStrings.albumsAddCount(ready.size) else DesktopStrings.albumsDropCount(ready.size),
                        color = if (ready.isEmpty()) colors.textSecondary else colors.accent,
                    )
                }
                InlyQuietAction(onClick = finish) { InlyLabel(DesktopStrings.cancel, color = colors.textSecondary) }
            }
        }
    }
    if (tiles.isEmpty()) {
        InlyLabel(
            if (mode == AlbumMode.ADD) DesktopStrings.albumsNoPhotos else DesktopStrings.albumsPhotosEmpty,
            color = colors.textSecondary,
        )
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(InlySize.callAvatar),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xs),
    ) {
        itemsIndexed(tiles, key = { _, photo -> photo.messageId }) { index, photo ->
            AlbumTile(photo, index + 1, if (selecting) photo.messageId in chosen else null, fileOf) {
                when {
                    !selecting -> onOpen(photo)
                    photo.messageId in chosen -> chosen -= photo.messageId
                    else -> chosen += photo.messageId
                }
            }
        }
    }
}

/** Плитка фото; [selected] — отметка, `null` — отметок нет. */
@Composable
private fun AlbumTile(photo: AlbumPhoto, number: Int, selected: Boolean?, fileOf: (String) -> File, onClick: () -> Unit) {
    val label = when {
        photo.localFile != null -> DesktopStrings.albumsPhoto(number)
        photo.canDownload -> DesktopStrings.albumsPhotoDownload(number)
        else -> DesktopStrings.albumsPhotoMissing(number)
    }
    Box(
        Modifier.aspectRatio(1f).clip(InlyRadius.captureShape).background(InlyDesktop.colors.surfaceCard)
            .clickable(role = if (selected == null) Role.Button else Role.Checkbox, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val image = rememberPhoto(photo.localFile, fileOf)
        if (image != null) {
            Image(image, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            DesktopIconImage(DesktopIcon.ALBUM, InlyDesktop.colors.textSecondary)
        }
        if (selected != null) Box(Modifier.align(Alignment.TopEnd).padding(InlySpacing.xs)) { InlyCheckmark(selected) }
    }
}

/** Фото плитки, читается в фоне. */
@Composable
private fun rememberPhoto(name: String?, fileOf: (String) -> File): ImageBitmap? =
    produceState<ImageBitmap?>(null, name) {
        value = withContext(Dispatchers.IO) {
            name?.let { file -> runCatching { thumbnail(fileOf(file).readBytes()) }.getOrNull() }
        }
    }.value

/** Уменьшенная копия: сетка из десятков полных фото заняла бы сотни мегабайт. */
private fun thumbnail(bytes: ByteArray): ImageBitmap = SkiaImage.makeFromEncoded(bytes).use { image ->
    val scale = (THUMB_SIDE.toFloat() / minOf(image.width, image.height)).coerceAtMost(1f)
    val width = (image.width * scale).toInt().coerceAtLeast(1)
    val height = (image.height * scale).toInt().coerceAtLeast(1)
    Surface.makeRasterN32Premul(width, height).use { surface ->
        val source = Rect.makeWH(image.width.toFloat(), image.height.toFloat())
        val target = Rect.makeWH(width.toFloat(), height.toFloat())
        surface.canvas.drawImageRect(image, source, target, SamplingMode.MITCHELL, null, true)
        surface.makeImageSnapshot().use { it.toComposeImageBitmap() }
    }
}
