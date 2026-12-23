/*
 * TileMath.kt
 * Inly Android · Кит · Карта
 *
 * Что делает: проекция Меркатора плиточных карт: координаты ↔ доли мира, размер метра, масштаб для показа всех точек.
 * Зачем: карта без внешней библиотеки; расчёты проверяются тестом (C-0118, ADR-106).
 * Связи: InlyTileMap и InlyMapState. Папка общая с десктопом, поэтому здесь нет Android и темы приложения.
 */

package chat.inly.messenger.designsystem.components.map

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

/** Плитка [x], [y] масштаба [zoom]. */
public data class TileKey(val zoom: Int, val x: Int, val y: Int)

/** Расчёты плиточной карты: мир — квадрат со стороной 1, начало слева сверху. */
public object TileMath {
    /** Самый крупный масштаб плиток OpenStreetMap. */
    public const val MAX_ZOOM: Int = 19

    /** Самый мелкий масштаб просмотра. */
    public const val MIN_ZOOM: Int = 2

    /** Предел широты проекции. */
    private const val MAX_LATITUDE = 85.0511
    private const val HALF_TURN = 180.0
    private const val FULL_TURN = 360.0
    private const val EQUATOR_METERS = 40_075_016.686

    /** Доля мира по горизонтали. */
    public fun worldX(longitude: Double): Double = (longitude + HALF_TURN) / FULL_TURN

    /** Доля мира по вертикали. */
    public fun worldY(latitude: Double): Double {
        val rad = Math.toRadians(latitude.coerceIn(-MAX_LATITUDE, MAX_LATITUDE))
        return (1 - ln(tan(rad) + 1 / cos(rad)) / PI) / 2
    }

    /** Долгота по доле мира. */
    public fun longitude(worldX: Double): Double = worldX * FULL_TURN - HALF_TURN

    /** Широта по доле мира. */
    public fun latitude(worldY: Double): Double = Math.toDegrees(atan(sinh(PI * (1 - 2 * worldY))))

    /** Доля мира, которую занимает [meters] на широте [latitude]. */
    public fun worldSize(meters: Double, latitude: Double): Double =
        meters / (EQUATOR_METERS * cos(Math.toRadians(latitude.coerceIn(-MAX_LATITUDE, MAX_LATITUDE))))

    /** Масштаб, при котором размах [spanX] × [spanY] (доли мира) входит в [tilesX] × [tilesY] плиток. */
    public fun fitZoom(spanX: Double, spanY: Double, tilesX: Double, tilesY: Double, max: Double): Double {
        val byX = if (spanX > 0) log2(tilesX / spanX) else max
        val byY = if (spanY > 0) log2(tilesY / spanY) else max
        return min(byX, byY).coerceIn(MIN_ZOOM.toDouble(), max)
    }

    /** Плитки, видимые в окне: центр в долях мира, стороны в плитках масштаба [zoom]. */
    public fun visible(centerX: Double, centerY: Double, tilesX: Double, tilesY: Double, zoom: Int): List<TileKey> {
        val count = 2.0.pow(zoom)
        val left = floor(centerX * count - tilesX / 2).toInt()
        val right = floor(centerX * count + tilesX / 2).toInt()
        val top = floor(centerY * count - tilesY / 2).toInt().coerceAtLeast(0)
        val bottom = floor(centerY * count + tilesY / 2).toInt().coerceAtMost(count.toInt() - 1)
        return (top..bottom).flatMap { y -> (left..right).map { x -> TileKey(zoom, x, y) } }
    }
}
