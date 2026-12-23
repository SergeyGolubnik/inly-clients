/*
 * InlyTileMap.kt
 * Inly Android · Кит · Карта
 *
 * Что делает: рисует плитки карты, точки с кругом точности и подписью и обязательную подпись поставщика; двигается
 * пальцем или мышью, масштаб — щипком и двойным касанием.
 * Зачем: одна карта без ключей и внешних библиотек на телефоне и компьютере (C-0118, ADR-106).
 * Связи: InlyMapState, TileMath; плитки — MapTiles из :services. Папка общая с десктопом: цвета приходят параметром.
 */

package chat.inly.messenger.designsystem.components.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow

/**
 * Карта с точками [points].
 *
 * @param state положение карты.
 * @param description что на карте, для чтения с экрана.
 * @param attribution подпись поставщика плиток, всегда видна.
 * @param load картинка плитки; `null` — нет сети.
 */
@Composable
public fun InlyTileMap(
    state: InlyMapState,
    points: List<InlyMapPoint>,
    style: InlyMapStyle,
    description: String,
    attribution: String,
    load: suspend (TileKey) -> ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val side = with(LocalDensity.current) { TILE_SIDE.toPx().toDouble() }
    SideEffect { state.tileSide = side }
    LoadTiles(state, load)
    // Пока карту не двигали, она следует за точками.
    LaunchedEffect(points, state.size) { if (!state.moved) state.show(points) }
    val measurer = rememberTextMeasurer()
    Box(modifier = modifier.clipToBounds().background(style.ground)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = description }
                .onSizeChanged { state.size = it.toSize() }
                .pointerInput(state) {
                    detectTransformGestures { center, pan, zoom, _ -> state.transform(center, pan, zoom.toDouble()) }
                }
                .pointerInput(state) {
                    detectTapGestures(onDoubleTap = { state.transform(it, Offset.Zero, 2.0) })
                },
        ) {
            drawTiles(state, style)
            points.forEach { drawPoint(state, it, style, measurer) }
        }
        if (attribution.isNotEmpty()) {
            BasicText(
                text = attribution,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .background(style.plate)
                    .padding(horizontal = InlySpacing.xs, vertical = InlySpacing.xxxs),
                style = style.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Загружает только видимые плитки, без запаса: правила OpenStreetMap запрещают предзагрузку. */
@Composable
private fun LoadTiles(state: InlyMapState, load: suspend (TileKey) -> ImageBitmap?) {
    val scope = rememberCoroutineScope()
    val busy = remember(state) { mutableSetOf<TileKey>() }
    val wanted by remember(state) { derivedStateOf { state.wanted() } }
    LaunchedEffect(wanted) {
        for (key in wanted) {
            if (key in state.tiles || !busy.add(key)) continue
            scope.launch {
                try {
                    // Пока очередь дошла, карту могли увести.
                    if (key !in state.wanted()) return@launch
                    val image = load(key)
                    if (image != null) {
                        state.put(key, image, state.wanted().toSet())
                    } else if (state.tiles.isEmpty()) {
                        state.unavailable = true
                    }
                } finally {
                    busy.remove(key)
                }
            }
        }
    }
}

/** Видимые плитки; на стыке 180-го меридиана номера заворачиваются. */
private fun InlyMapState.wanted(): List<TileKey> {
    if (size.width <= 0f || size.height <= 0f) return emptyList()
    return visible().map { it.wrapped() }.distinct()
}

private fun InlyMapState.visible(): List<TileKey> {
    val shown = worldSide / 2.0.pow(tileZoom)
    return TileMath.visible(centerX, centerY, size.width / shown, size.height / shown, tileZoom)
}

private fun TileKey.wrapped(): TileKey = copy(x = x.mod(1 shl zoom))

private fun DrawScope.drawTiles(state: InlyMapState, style: InlyMapStyle) {
    val shown = state.worldSide / 2.0.pow(state.tileZoom)
    val filter = if (style.dark) DIMMED else null
    for (key in state.visible()) {
        val image = state.tiles[key.wrapped()] ?: continue
        val count = 2.0.pow(key.zoom)
        val corner = state.toScreen(key.x / count, key.y / count)
        drawImage(
            image = image,
            dstOffset = IntOffset(floor(corner.x).toInt(), floor(corner.y).toInt()),
            // Округление вверх закрывает щели между плитками.
            dstSize = IntSize(ceil(shown).toInt() + 1, ceil(shown).toInt() + 1),
            colorFilter = filter,
            filterQuality = FilterQuality.Medium,
        )
    }
}

private fun DrawScope.drawPoint(state: InlyMapState, point: InlyMapPoint, style: InlyMapStyle, text: TextMeasurer) {
    val center = state.toScreen(TileMath.worldX(point.longitude), TileMath.worldY(point.latitude))
    val color = if (point.dimmed) style.muted else style.accent
    val dot = DOT_RADIUS.toPx()
    point.accuracy?.let { meters ->
        val radius = (TileMath.worldSize(meters.toDouble(), point.latitude) * state.worldSide).toFloat()
        if (radius > dot) {
            drawCircle(color.copy(alpha = ACCURACY_FILL), radius, center)
            drawCircle(color.copy(alpha = ACCURACY_LINE), radius, center, style = Stroke(LINE.toPx()))
        }
    }
    drawCircle(Color.White, dot + RING.toPx(), center)
    drawCircle(color, dot, center)
    val label = point.label ?: return
    val measured = text.measure(
        text = label,
        style = style.label,
        overflow = TextOverflow.Ellipsis,
        maxLines = 1,
        constraints = Constraints(maxWidth = LABEL_WIDTH.roundToPx()),
    )
    val pad = InlySpacing.xxs.toPx()
    val corner = Offset(center.x - measured.size.width / 2f, center.y + dot + RING.toPx() + pad * 2)
    drawRect(
        color = style.plate,
        topLeft = Offset(corner.x - pad, corner.y - pad / 2),
        size = androidx.compose.ui.geometry.Size(measured.size.width + pad * 2, measured.size.height + pad),
    )
    drawText(measured, topLeft = corner)
}

/** Сторона плитки 256 px на экране: на плотных экранах надписи карты остаются читаемыми. */
private val TILE_SIDE = 192.dp
private val DOT_RADIUS = 10.dp
private val RING = 3.dp
private val LINE = 1.dp
private val LABEL_WIDTH = 140.dp
private const val ACCURACY_FILL = 0.15f
private const val ACCURACY_LINE = 0.4f
private const val DIM = 0.72f

/** Плитки в тёмной теме: темнее, цвета прежние. */
private val DIMMED = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(DIM, DIM, DIM, 1f) })
