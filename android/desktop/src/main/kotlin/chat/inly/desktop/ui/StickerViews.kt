/*
 * StickerViews.kt
 * Inly Desktop · Чат
 *
 * Что делает: стикеры на десктопе (C-0072, ADR-079): картинка стикера по ссылке `st` (нет набора — качает его целиком,
 *   пока нет — эмодзи) и всплывающий выбор у поля ввода: недавние и наборы сеткой.
 * Зачем: паритет с телефоном — десктоп и показывает, и отправляет стикеры.
 * Связи: StickerStore (DesktopGraph.stickers); ChatPane (пузырь и поле ввода).
 */

package chat.inly.desktop.ui

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.services.stickers.StickerStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import org.jetbrains.skia.Image as SkiaImage

/** Размер стикера в ленте. */
internal val STICKER_SIZE: Dp = 160.dp

/** Ячейка сетки выбора. */
private val PICKER_CELL: Dp = 72.dp

/** Ширина и наибольшая высота окна выбора. */
private val PICKER_WIDTH: Dp = 340.dp
private val PICKER_HEIGHT: Dp = 360.dp

/** Картинка [sticker] размером [size]; нет на устройстве — качает набор, до этого эмодзи. */
@Composable
internal fun StickerImage(sticker: ChatSticker, store: StickerStore, size: Dp) {
    // Перечитать после загрузки набора.
    var attempt by remember(sticker) { mutableIntStateOf(0) }
    val image: ImageBitmap? = remember(sticker, attempt) {
        store.image(sticker)?.let { bytes -> runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull() }
    }
    if (image == null) {
        LaunchedEffect(sticker.pack, attempt) { if (attempt == 0 && store.ensure(sticker.pack)) attempt++ }
    }
    StickerContent(sticker.emoji, image, size)
}

/** Свой стикер сообщения (C-0126): картинка из файла [file]; пока его нет — эмодзи [emoji]. */
@Composable
internal fun OwnStickerImage(emoji: String, file: File?, size: Dp) {
    val image: ImageBitmap? = remember(file?.path) {
        runCatching { file?.readBytes()?.let { SkiaImage.makeFromEncoded(it).toComposeImageBitmap() } }.getOrNull()
    }
    StickerContent(emoji, image, size)
}

/** Картинка или крупное эмодзи; для VoiceOver — «Стикер 👋». */
@Composable
private fun StickerContent(emoji: String, image: ImageBitmap?, size: Dp) {
    Box(
        modifier = Modifier.size(size).semantics { contentDescription = DesktopStrings.stickerPreview(emoji) },
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(bitmap = image, contentDescription = null, modifier = Modifier.size(size))
        } else {
            Text(text = emoji, fontSize = (size.value * EMOJI_SHARE).sp)
        }
    }
}

/** Доля размера стикера под эмодзи-заглушку. */
private const val EMOJI_SHARE = 0.45f

/** Всплывающий выбор стикера над полем ввода: вкладки «Недавние», «Мои» (C-0126) и наборы, сетка 4 в ряд. */
@Composable
internal fun StickerPicker(store: StickerStore, onPick: (ChatSticker) -> Unit, onDismiss: () -> Unit) {
    val colors = InlyDesktop.colors
    val packs by store.packs.collectAsState()
    val recent by store.recent.collectAsState()
    val own by store.own.collectAsState()
    val scope = rememberCoroutineScope()
    // Новый стикер из файла ждёт эмодзи.
    var draft by remember { mutableStateOf<ByteArray?>(null) }
    // Вкладка: -1 — недавние, -2 — мои, иначе номер набора.
    var tab by remember { mutableStateOf(if (recent.isEmpty()) 0 else RECENT_TAB) }
    val shown = when (tab) {
        OWN_TAB -> own
        RECENT_TAB -> recent
        else -> packs.getOrNull(tab)?.stickers.orEmpty()
    }
    Popup(
        alignment = Alignment.BottomStart,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            modifier = Modifier.width(PICKER_WIDTH).heightIn(max = PICKER_HEIGHT)
                .background(colors.surfaceCard, InlyRadius.cardShape)
                .border(InlySize.hairline, colors.surfaceCardStroke, InlyRadius.cardShape)
                .padding(InlySpacing.s),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.xs),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs), verticalAlignment = Alignment.CenterVertically) {
                if (recent.isNotEmpty()) TextTab(DesktopStrings.stickersRecent, tab == RECENT_TAB) { tab = RECENT_TAB }
                TextTab(DesktopStrings.stickersOwn, tab == OWN_TAB) { tab = OWN_TAB }
                packs.forEachIndexed { index, pack ->
                    Box(
                        modifier = Modifier.clickable { tab = index }
                            .background(if (tab == index) colors.controlFill else colors.surfaceCard, InlyRadius.circle)
                            .padding(InlySpacing.xxs),
                    ) { StickerImage(pack.cover, store, InlySize.icon) }
                }
            }
            val picked = draft
            if (picked != null) {
                EmojiChoice { emoji ->
                    draft = null
                    scope.launch { store.addOwn(picked, emoji) }
                }
                return@Column
            }
            if (tab == OWN_TAB && own.isEmpty()) {
                Text(
                    text = DesktopStrings.stickersOwnEmpty,
                    style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                    color = colors.textSecondary,
                )
            }
            LazyVerticalGrid(columns = GridCells.Fixed(PICKER_COLUMNS), modifier = Modifier.fillMaxWidth()) {
                if (tab == OWN_TAB) {
                    item(key = "add") {
                        AddCell { file -> scope.launch { draft = withContext(Dispatchers.IO) { StickerMaker.webp(file) } } }
                    }
                }
                items(shown, key = { "${it.pack}/${it.id}" }) { sticker ->
                    ContextMenuArea(items = {
                        if (!sticker.isOwn) emptyList() else {
                            listOf(ContextMenuItem(DesktopStrings.stickerRemove) { scope.launch { store.removeOwn(sticker.id) } })
                        }
                    }) {
                        Box(
                            modifier = Modifier.aspectRatio(1f).clickable { onPick(sticker) }.padding(InlySpacing.xxs),
                            contentAlignment = Alignment.Center,
                        ) { StickerImage(sticker, store, PICKER_CELL) }
                    }
                }
            }
        }
    }
}

/** Вкладка словом: «Недавние», «Мои». */
@Composable
private fun TextTab(title: String, selected: Boolean, onClick: () -> Unit) {
    val colors = InlyDesktop.colors
    Text(
        text = title,
        style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD),
        color = if (selected) colors.accent else colors.textSecondary,
        modifier = Modifier.clickable(onClick = onClick).padding(InlySpacing.xs),
    )
}

/** «Плюс» первой ячейкой «Моих»: системный выбор картинки. */
@Composable
private fun AddCell(onFile: (File) -> Unit) {
    val colors = InlyDesktop.colors
    Box(
        modifier = Modifier.padding(InlySpacing.xxs).aspectRatio(1f).background(colors.controlFill, InlyRadius.cardShape)
            .clickable {
                val dialog = FileDialog(null as Frame?, DesktopStrings.stickerAdd, FileDialog.LOAD)
                dialog.isVisible = true
                dialog.file?.let { onFile(File(dialog.directory, it)) }
            }
            .semantics { contentDescription = DesktopStrings.stickerAdd },
        contentAlignment = Alignment.Center,
    ) { DesktopIconImage(icon = DesktopIcon.ADD, tint = colors.accent) }
}

/** Эмодзи нового стикера: касание сохраняет его. */
@Composable
private fun EmojiChoice(onPick: (String) -> Unit) {
    Text(
        text = DesktopStrings.stickerEmoji,
        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
        color = InlyDesktop.colors.textSecondary,
    )
    LazyVerticalGrid(columns = GridCells.Adaptive(InlySize.touchTarget), modifier = Modifier.fillMaxWidth()) {
        items(StickerMaker.EMOJI) { emoji ->
            Box(modifier = Modifier.size(InlySize.touchTarget).clickable { onPick(emoji) }, contentAlignment = Alignment.Center) {
                Text(text = emoji, style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE))
            }
        }
    }
}

/** Вкладки без номера набора. */
private const val RECENT_TAB = -1
private const val OWN_TAB = -2

/** Стикеров в ряду выбора. */
private const val PICKER_COLUMNS = 4
