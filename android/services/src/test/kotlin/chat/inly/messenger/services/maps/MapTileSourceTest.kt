/*
 * MapTileSourceTest.kt
 * Inly Android · Services · Тесты · Карты
 *
 * Что делает: проверяет выбор поставщика плиток из конфига.
 * Зачем: неверный адрес не должен оставить людей без карты или увести запросы на http (C-0118, ADR-106).
 * Связи: проверяет MapTileSource.
 */

package chat.inly.messenger.services.maps

import org.junit.Assert.assertEquals
import org.junit.Test

/** Тесты поставщика плиток. */
class MapTileSourceTest {
    /** Полный https-шаблон с подписью берётся из конфига. */
    @Test
    fun configReplacesTheProvider() {
        val url = "https://tiles.example.org/{z}/{x}/{y}.png"
        assertEquals(MapTileSource(url, "© Example"), MapTileSource.of(url, "© Example"))
    }

    /** Пусто, http, неполный шаблон или нет подписи — OpenStreetMap. */
    @Test
    fun brokenConfigFallsBack() {
        val osm = MapTileSource.OPEN_STREET_MAP
        assertEquals(osm, MapTileSource.of(null, null))
        assertEquals(osm, MapTileSource.of("http://tiles.example.org/{z}/{x}/{y}.png", "© Example"))
        assertEquals(osm, MapTileSource.of("https://tiles.example.org/{z}/{x}.png", "© Example"))
        assertEquals(osm, MapTileSource.of("https://tiles.example.org/{z}/{x}/{y}.png", " "))
    }
}
