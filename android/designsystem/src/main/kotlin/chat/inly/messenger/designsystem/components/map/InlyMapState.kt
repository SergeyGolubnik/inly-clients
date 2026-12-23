/*
 * InlyMapState.kt
 * Inly Android · Кит · Карта
 *
 * Что делает: положение карты (центр и масштаб), загруженные плитки и показ всех точек сразу.
 * Зачем: кнопки «крупнее», «мельче» и «показать всех» экрана управляют картой без жестов (C-0118).
 * Связи: рисует InlyTileMap; плитки приносит функция экрана. Папка общая с десктопом.
 */

package chat.inly.messenger.designsystem.components.map

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.floor
import kotlin.math.pow

/**
 * Точка на карте.
 *
 * @property id ключ точки.
 * @property latitude широта.
 * @property longitude долгота.
 * @property accuracy радиус точности, метры; `null` — круг не рисуется.
 * @property label имя под точкой; `null` — без подписи.
 * @property dimmed точка давно не обновлялась.
 */
public data class InlyMapPoint(
    val id: String,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Int? = null,
    val label: String? = null,
    val dimmed: Boolean = false,
)

/** Положение карты и её плитки. */
@Stable
public class InlyMapState {
    internal var centerX by mutableDoubleStateOf(TileMath.worldX(0.0))
    internal var centerY by mutableDoubleStateOf(TileMath.worldY(0.0))
    internal var zoom by mutableDoubleStateOf(DEFAULT_ZOOM)

    /** Размер окна, px. */
    internal var size by mutableStateOf(Size.Zero)

    /** Сторона плитки на экране, px. */
    internal var tileSide by mutableDoubleStateOf(1.0)

    /** Загруженные плитки. */
    internal val tiles = mutableStateMapOf<TileKey, ImageBitmap>()

    /** Последняя плитка не загрузилась и показать нечего. */
    public var unavailable: Boolean by mutableStateOf(false)
        internal set

    /** Человек сам двигал карту: новые точки её не перемещают. */
    public var moved: Boolean by mutableStateOf(false)
        internal set

    /** Масштаб плиток для текущего вида. */
    internal val tileZoom: Int
        get() = floor(zoom + HALF).toInt().coerceIn(TileMath.MIN_ZOOM, TileMath.MAX_ZOOM)

    /** Сторона всего мира на экране, px. */
    internal val worldSide: Double get() = tileSide * 2.0.pow(zoom)

    /** Место точки мира на экране. */
    internal fun toScreen(worldX: Double, worldY: Double): Offset = Offset(
        x = ((worldX - centerX) * worldSide + size.width / 2).toFloat(),
        y = ((worldY - centerY) * worldSide + size.height / 2).toFloat(),
    )

    /** Крупнее (больше нуля) или мельче на [steps] ступеней вокруг середины. */
    public fun zoomBy(steps: Double) {
        moved = true
        zoom = (zoom + steps).coerceIn(TileMath.MIN_ZOOM.toDouble(), TileMath.MAX_ZOOM.toDouble())
    }

    /** Жест: сдвиг [pan] и увеличение [factor] вокруг [anchor], px. */
    internal fun transform(anchor: Offset, pan: Offset, factor: Double) {
        moved = true
        val before = worldSide
        val x = centerX + (anchor.x - size.width / 2) / before
        val y = centerY + (anchor.y - size.height / 2) / before
        zoom = (zoom + kotlin.math.log2(factor))
            .coerceIn(TileMath.MIN_ZOOM.toDouble(), TileMath.MAX_ZOOM.toDouble())
        val after = worldSide
        centerX = (x - (anchor.x + pan.x - size.width / 2) / after).mod(1.0)
        centerY = (y - (anchor.y + pan.y - size.height / 2) / after).coerceIn(0.0, 1.0)
    }

    /** Показывает все [points]; одну — крупно. */
    public fun show(points: List<InlyMapPoint>) {
        if (points.isEmpty()) return
        val xs = points.map { TileMath.worldX(it.longitude) }
        val ys = points.map { TileMath.worldY(it.latitude) }
        centerX = (xs.min() + xs.max()) / 2
        centerY = (ys.min() + ys.max()) / 2
        // Круг точности тоже должен поместиться.
        val margin = points.maxOf { TileMath.worldSize((it.accuracy ?: 0).toDouble() * 2, it.latitude) }
        if (size != Size.Zero) {
            zoom = TileMath.fitZoom(
                spanX = xs.max() - xs.min() + margin,
                spanY = ys.max() - ys.min() + margin,
                tilesX = size.width / tileSide * FIT_SHARE,
                tilesY = size.height / tileSide * FIT_SHARE,
                max = DEFAULT_ZOOM,
            )
        }
        moved = false
    }

    /** Запоминает плитку; далёкие от вида выбрасываются. */
    internal fun put(key: TileKey, image: ImageBitmap, wanted: Set<TileKey>) {
        if (tiles.size >= MAX_TILES) tiles.keys.filterNot(wanted::contains).take(tiles.size / 2).forEach(tiles::remove)
        tiles[key] = image
        unavailable = false
    }

    private companion object {
        /** Масштаб улицы. */
        const val DEFAULT_ZOOM = 16.0
        const val HALF = 0.5

        /** Точки занимают не всё окно: вокруг остаётся поле. */
        const val FIT_SHARE = 0.65
        const val MAX_TILES = 96
    }
}
