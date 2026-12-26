/*
 * ChatStickerEditor.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: новый стикер из фото (C-0126, ADR-115): рамка со сдвигом и масштабом, форма, эмодзи; готовая картинка —
 *   WebP 512 px с прозрачностью.
 * Зачем: свой стикер делается за три касания, без сторонних программ; фото никуда не уходит, пока стикер не отправлен.
 * Связи: StickerCrop (кадр), ChatStickerSheet (открывает); аналог на iOS — StickerEditorView.swift.
 */

package chat.inly.messenger.features.communication.chat.views

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.core.R
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.controls.InlySegmentedPicker
import chat.inly.messenger.designsystem.components.controls.InlySliderRow
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.model.StickerCrop
import chat.inly.messenger.features.communication.chat.model.StickerShape
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Большая сторона фото в редакторе, px: запас на увеличение без лишней памяти. */
private const val SOURCE_SIDE = 1600

/** Качество WebP: 512 px занимают десятки килобайт. */
private const val QUALITY = 90

/**
 * Редактор стикера.
 *
 * @param photo выбранное фото.
 * @param onSave готовая картинка и эмодзи.
 */
@Composable
internal fun ChatStickerEditor(photo: Bitmap, onSave: (ByteArray, String) -> Unit, modifier: Modifier = Modifier) {
    var shape by remember { mutableStateOf(StickerShape.SQUARE) }
    var crop by remember { mutableStateOf(StickerCrop()) }
    var emoji by remember { mutableStateOf(StickerCrop.EMOJI.first()) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.m),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        StickerFrame(photo, crop, shape) { crop = it }
        InlyHintText(text = stringResource(R.string.chat_sticker_own_hint))
        // Ползунок — для тех, кому трудно жест двумя пальцами, и для TalkBack.
        InlySliderRow(
            title = stringResource(R.string.chat_sticker_own_zoom),
            icon = InlyIcon.IMAGE,
            value = crop.zoom,
            valueRange = 1f..StickerCrop.MAX_ZOOM,
            onValueChange = { crop = crop.moved(0f, 0f, it / crop.zoom, photo.width, photo.height, shape) },
        )
        InlySegmentedPicker(
            title = stringResource(R.string.chat_sticker_own_shape),
            options = SHAPES,
            selected = shape,
            onSelect = {
                shape = it
                crop = StickerCrop()
            },
        ) { option -> stringResource(option.title()) }
        EmojiRow(emoji) { emoji = it }
        InlyPrimaryButton(
            title = stringResource(R.string.chat_sticker_own_add),
            enabled = !saving,
            modifier = Modifier.testTag("sticker.save"),
            onClick = {
                saving = true
                scope.launch {
                    val image = withContext(Dispatchers.Default) { StickerRender.webp(photo, crop, shape) }
                    onSave(image, emoji)
                }
            },
        )
    }
}

private val SHAPES = persistentListOf(StickerShape.SQUARE, StickerShape.CIRCLE, StickerShape.FULL)

private fun StickerShape.title(): Int = when (this) {
    StickerShape.SQUARE -> R.string.chat_sticker_own_shape_square
    StickerShape.CIRCLE -> R.string.chat_sticker_own_shape_circle
    StickerShape.FULL -> R.string.chat_sticker_own_shape_full
}

/** Рамка: фото рисуется тем же кодом, что и готовая картинка. */
@Composable
private fun StickerFrame(photo: Bitmap, crop: StickerCrop, shape: StickerShape, onCrop: (StickerCrop) -> Unit) {
    val label = stringResource(R.string.chat_sticker_own_editor)
    // Жест живёт дольше одного кадра: читает свежие значения, а не захваченные при запуске.
    val current by rememberUpdatedState(crop)
    Box(
        modifier = Modifier
            .widthIn(max = InlySize.qrCode)
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(InlyRadius.cardShape)
            .background(InlyTheme.colors.controlFill)
            .semantics { contentDescription = label }
            .pointerInput(photo, shape) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val side = size.width.toFloat()
                    onCrop(current.moved(pan.x / side, pan.y / side, zoom, photo.width, photo.height, shape))
                }
            },
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawIntoCanvas { StickerRender.draw(it.nativeCanvas, size.width, photo, crop, shape) }
        }
    }
}

/** Ряд эмодзи: выбранное — на заливке кита. */
@Composable
private fun EmojiRow(selected: String, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xs)) {
        InlyText(
            text = stringResource(R.string.chat_sticker_own_emoji),
            style = InlyTheme.typography.footnoteEmphasized,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
            items(StickerCrop.EMOJI) { emoji ->
                val isSelected = emoji == selected
                Row(
                    modifier = Modifier
                        .size(InlySize.touchTarget)
                        .clip(InlyRadius.circle)
                        .background(if (isSelected) InlyTheme.colors.controlFill else InlyTheme.colors.screenBackground)
                        .clickable(role = Role.RadioButton) { onPick(emoji) }
                        .semantics { this.selected = isSelected },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InlyText(text = emoji, style = InlyTheme.typography.sheetTitle)
                }
            }
        }
    }
}

/** Рисование и сохранение стикера. */
internal object StickerRender {
    /** Картинка кадра [crop] фото [photo]: WebP [StickerCrop.SIDE] px с прозрачностью. */
    fun webp(photo: Bitmap, crop: StickerCrop, shape: StickerShape): ByteArray {
        val target = Bitmap.createBitmap(StickerCrop.SIDE, StickerCrop.SIDE, Bitmap.Config.ARGB_8888)
        draw(android.graphics.Canvas(target), StickerCrop.SIDE.toFloat(), photo, crop, shape)
        @Suppress("DEPRECATION") // до Android 11 формат один
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        return ByteArrayOutputStream().also { target.compress(format, QUALITY, it) }.toByteArray()
    }

    /** Кадр на [canvas] стороной [side]: белая кромка формы, внутри — фото. */
    fun draw(canvas: android.graphics.Canvas, side: Float, photo: Bitmap, crop: StickerCrop, shape: StickerShape) {
        val frame = crop.rect(photo.width, photo.height, shape)
        val target = RectF(
            frame.left * side,
            frame.top * side,
            (frame.left + frame.width) * side,
            (frame.top + frame.height) * side,
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (shape == StickerShape.FULL) {
            canvas.drawBitmap(photo, null, target, paint)
            return
        }
        val round = if (shape == StickerShape.CIRCLE) side / 2 else side * StickerCrop.CORNER
        val edge = side * StickerCrop.EDGE
        paint.color = android.graphics.Color.WHITE
        canvas.drawRoundRect(RectF(0f, 0f, side, side), round, round, paint)
        // Фото обрезается маской, а не clipPath: край сглажен.
        val inner = RectF(edge, edge, side - edge, side - edge)
        val layer = canvas.saveLayer(inner, null)
        canvas.drawRoundRect(inner, round - edge, round - edge, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(photo, null, target, paint)
        canvas.restoreToCount(layer)
    }

    /** Фото [uri] для редактора: с учётом поворота камеры, не крупнее [SOURCE_SIDE]; не прочиталось — `null`. */
    fun load(context: Context, uri: Uri): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val big = maxOf(info.size.width, info.size.height)
            if (big > SOURCE_SIDE) {
                val scale = SOURCE_SIDE.toFloat() / big
                decoder.setTargetSize(
                    (info.size.width * scale).toInt().coerceAtLeast(1),
                    (info.size.height * scale).toInt().coerceAtLeast(1),
                )
            }
        }
    } catch (error: IOException) {
        AppLog.note("свой стикер: фото не прочиталось (${error.javaClass.simpleName})")
        null
    } catch (error: SecurityException) {
        AppLog.note("свой стикер: нет доступа к фото (${error.javaClass.simpleName})")
        null
    }
}
