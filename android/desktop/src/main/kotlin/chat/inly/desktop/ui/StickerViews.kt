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
    Box(
        modifier = Modifier.size(size).semantics { contentDescription = sticker.emoji },
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(bitmap = image, contentDescription = sticker.emoji, modifier = Modifier.size(size))
        } else {
            Text(text = sticker.emoji, fontSize = (size.value * EMOJI_SHARE).sp)
        }
    }
}

/** Доля размера стикера под эмодзи-заглушку. */
private const val EMOJI_SHARE = 0.45f

/** Всплывающий выбор стикера над полем ввода: вкладки «Недавние» и наборы, сетка 4 в ряд. */
@Composable
internal fun StickerPicker(store: StickerStore, onPick: (ChatSticker) -> Unit, onDismiss: () -> Unit) {
    val colors = InlyDesktop.colors
    val packs by store.packs.collectAsState()
    val recent by store.recent.collectAsState()
    // Вкладка: -1 — недавние, иначе номер набора.
    var tab by remember { mutableStateOf(if (recent.isEmpty()) 0 else -1) }
    val shown = if (tab < 0) recent else packs.getOrNull(tab)?.stickers.orEmpty()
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
                if (recent.isNotEmpty()) {
                    Text(
                        text = DesktopStrings.stickersRecent,
                        style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD),
                        color = if (tab < 0) colors.accent else colors.textSecondary,
                        modifier = Modifier.clickable { tab = -1 }.padding(InlySpacing.xxs),
                    )
                }
                packs.forEachIndexed { index, pack ->
                    Box(
                        modifier = Modifier.clickable { tab = index }
                            .background(if (tab == index) colors.controlFill else colors.surfaceCard, InlyRadius.circle)
                            .padding(InlySpacing.xxs),
                    ) { StickerImage(pack.cover, store, InlySize.icon) }
                }
            }
            LazyVerticalGrid(columns = GridCells.Fixed(PICKER_COLUMNS), modifier = Modifier.fillMaxWidth()) {
                items(shown, key = { "${it.pack}/${it.id}" }) { sticker ->
                    Box(
                        modifier = Modifier.aspectRatio(1f).clickable { onPick(sticker) }.padding(InlySpacing.xxs),
                        contentAlignment = Alignment.Center,
                    ) { StickerImage(sticker, store, PICKER_CELL) }
                }
            }
        }
    }
}

/** Стикеров в ряду выбора. */
private const val PICKER_COLUMNS = 4
