/*
 * TileMathTest.kt
 * Inly Android · Кит · Тесты · Карта
 *
 * Что делает: проверяет проекцию, масштаб «показать всех» и список плиток.
 * Зачем: ошибка в расчёте ставит метку человека не туда (C-0118).
 * Связи: проверяет TileMath.
 */

package chat.inly.messenger.designsystem.map

import chat.inly.messenger.designsystem.components.map.TileKey
import chat.inly.messenger.designsystem.components.map.TileMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.floor
import kotlin.math.pow

/** Тесты расчётов карты. */
class TileMathTest {
    /** Бранденбургские ворота в плитке, известной по таблице OSM. */
    @Test
    fun knownPlaceFallsIntoItsTile() {
        val count = 2.0.pow(ZOOM)
        assertEquals(8_800, floor(TileMath.worldX(LONGITUDE) * count).toInt())
        assertEquals(5_373, floor(TileMath.worldY(LATITUDE) * count).toInt())
    }

    /** Туда и обратно — то же место. */
    @Test
    fun projectionIsReversible() {
        assertEquals(LATITUDE, TileMath.latitude(TileMath.worldY(LATITUDE)), EPSILON)
        assertEquals(LONGITUDE, TileMath.longitude(TileMath.worldX(LONGITUDE)), EPSILON)
        assertEquals(-LATITUDE, TileMath.latitude(TileMath.worldY(-LATITUDE)), EPSILON)
    }

    /** Полюса не дают бесконечности. */
    @Test
    fun polesStayInsideTheWorld() {
        assertTrue(TileMath.worldY(90.0) in -EPSILON..EPSILON)
        assertTrue(TileMath.worldY(-90.0) in 1 - EPSILON..1 + EPSILON)
    }

    /** Одна точка — предельный масштаб, дальние точки — мельче. */
    @Test
    fun zoomFitsEveryPoint() {
        assertEquals(16.0, TileMath.fitZoom(0.0, 0.0, 2.0, 2.0, 16.0), EPSILON)
        assertEquals(3.0, TileMath.fitZoom(0.25, 0.1, 2.0, 2.0, 16.0), EPSILON)
        assertEquals(TileMath.MIN_ZOOM.toDouble(), TileMath.fitZoom(1.0, 1.0, 1.0, 1.0, 16.0), EPSILON)
    }

    /** За верхним и нижним краем мира плиток нет. */
    @Test
    fun visibleTilesStopAtTheEdge() {
        val tiles = TileMath.visible(0.5, 0.0, 2.0, 2.0, 2)
        assertTrue(tiles.all { it.y in 0..3 })
        assertTrue(TileKey(2, 2, 0) in tiles)
    }

    private companion object {
        const val LATITUDE = 52.51627
        const val LONGITUDE = 13.3777
        const val ZOOM = 14
        const val EPSILON = 1e-6
    }
}
