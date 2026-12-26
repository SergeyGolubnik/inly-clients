/*
 * StickerImage.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: картинка стикера (C-0072) — WebP из StickerStore стороной в [InlySize.sticker]; байты читаются в фоне,
 * пока картинки нет — эмодзи стикера крупно по центру.
 * Зачем: стикер ходит по сети ссылкой на набор (ADR-079), поэтому картинку даёт хранилище, а не сообщение; набор,
 * которого на устройстве нет, догружается целиком, и до загрузки видно эмодзи — сообщение читается и без файла.
 * Связи: StickerStore, ChatSticker; рисуют ChatStickerSheet и ChatBubbleItem.
 */

package chat.inly.messenger.features.communication.chat.views

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.services.stickers.StickerStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Доля стороны картинки под эмодзи-заглушку: примерно половина размера стикера. */
private const val EMOJI_SHARE = 0.45f

/** Сколько раз пробовать картинку после загрузки набора: набор приходит один раз, дальше — только эмодзи. */
private const val MAX_ATTEMPTS = 2

/**
 * Картинка стикера [sticker] стороной [size] из хранилища [store]; картинки нет — эмодзи по центру.
 *
 * @param sticker стикер сообщения, набора или «недавних».
 * @param store наборы на устройстве; `null` — стикеров в сборке нет, видно только эмодзи.
 * @param size сторона картинки.
 * @param modifier модификатор внешнего вида.
 */
@Composable
internal fun StickerImage(
    sticker: ChatSticker,
    store: StickerStore?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    // Попытки прочитать картинку: набор догружен — пробуем ещё раз.
    var attempt by remember(sticker) { mutableIntStateOf(0) }
    // Байты WebP читаются в фоне; картинки нет — `null`.
    val picture by produceState<ImageBitmap?>(initialValue = null, sticker, attempt) {
        value = withContext(Dispatchers.IO) { bitmapOf(store, sticker) }
    }
    // Набора нет на устройстве: качаем целиком и до загрузки показываем эмодзи (ADR-079 п.3).
    LaunchedEffect(sticker.pack, attempt) {
        // Повтор нужен, только пока картинки нет и попытки не кончились.
        val retry = picture == null && attempt < MAX_ATTEMPTS
        if (retry && store != null && store.ensure(sticker.pack)) attempt++
    }
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        StickerPictureContent(sticker.emoji, picture, size)
    }
}

/**
 * Свой стикер сообщения (C-0126): картинка вложения [picture] стороной [size]; пока файла нет — эмодзи [emoji].
 */
@Composable
internal fun OwnStickerImage(emoji: String, picture: ImageBitmap?, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        StickerPictureContent(emoji, picture, size)
    }
}

/** Картинка стикера; её нет — эмодзи крупно по центру. Для TalkBack — «Стикер 👋». */
@Composable
private fun StickerPictureContent(emoji: String, picture: ImageBitmap?, size: Dp) {
    val label = stringResource(R.string.chat_preview_sticker, emoji)
    if (picture != null) {
        Image(
            bitmap = picture,
            contentDescription = label,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
        )
    } else {
        InlyText(
            text = emoji,
            modifier = Modifier.semantics { contentDescription = label },
            style = InlyTheme.typography.pageTitle.copy(
                fontSize = with(LocalDensity.current) { (size * EMOJI_SHARE).toSp() },
            ),
        )
    }
}

/** WebP стикера [sticker] из хранилища [store] как картинка; `null` — набора или стикера нет на устройстве. */
private fun bitmapOf(store: StickerStore?, sticker: ChatSticker): ImageBitmap? {
    // Байты картинки: из ресурсов приложения или из папки загруженных наборов.
    val bytes = store?.image(sticker) ?: return null
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}

@InlyPreviews
@Composable
private fun StickerImagePreview() {
    InlyPreviewSurface {
        // Картинки нет — виден эмодзи: превью показывает запасной вид и размер стикера в ленте.
        StickerImage(sticker = ChatSticker("inly", "wave", "👋"), store = null, size = InlySize.sticker)
    }
}
