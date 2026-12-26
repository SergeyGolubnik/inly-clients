/*
 * StickerCropTest.kt
 * Inly Android · Тесты «Общения»
 *
 * Что проверяет: кадр нового стикера (C-0126) — фото закрывает рамку, не уходит из неё, масштаб в пределах.
 * Связи: StickerCrop; на iOS — OwnStickerTests.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.features.communication.chat.model.StickerCrop
import chat.inly.messenger.features.communication.chat.model.StickerShape
import org.junit.Assert.assertEquals
import org.junit.Test

/** Тесты кадра. */
class StickerCropTest {
    /** Квадрат закрыт фото целиком, «Целиком» — фото вписано. */
    @Test
    fun startFrame() {
        val square = StickerCrop().rect(1200, 600, StickerShape.SQUARE)
        assertEquals(2f, square.width, EPS)
        assertEquals(-0.5f, square.left, EPS)
        assertEquals(0f, square.top, EPS)
        val full = StickerCrop().rect(1200, 600, StickerShape.FULL)
        assertEquals(1f, full.width, EPS)
        assertEquals(0.25f, full.top, EPS)
    }

    /** Сдвиг упирается в край фото, масштаб — в 1 и [StickerCrop.MAX_ZOOM]. */
    @Test
    fun staysInside() {
        val far = StickerCrop().moved(9f, 9f, 1f, 1200, 600, StickerShape.CIRCLE)
        assertEquals(0.5f, far.x, EPS)
        assertEquals(0f, far.y, EPS)
        val big = far.moved(0f, 0f, 100f, 1200, 600, StickerShape.CIRCLE)
        assertEquals(StickerCrop.MAX_ZOOM, big.zoom, EPS)
        val back = big.moved(0f, 0f, 0.001f, 1200, 600, StickerShape.CIRCLE)
        assertEquals(1f, back.zoom, EPS)
        assertEquals(0.5f, back.x, EPS)
    }

    private companion object {
        const val EPS = 0.001f
    }
}
