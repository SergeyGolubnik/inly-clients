/*
 * AvatarGeometryTest.kt
 * Inly Android · Services · Тесты · Общение
 *
 * Что делает: проверяет арифметику фото профиля: центральный квадрат, шаг уменьшения при чтении, пределы iOS
 * (сторона 512, до 200 КБ, пять качеств по убыванию) и коды языка интерфейса.
 * Зачем: кадр и размер общие с iOS (`AvatarImage`), а сервер отказывает слишком большому фото (`image_too_large`).
 * Связи: проверяет AvatarGeometry и InterfaceLanguage.
 */

package chat.inly.messenger.services.communication

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** Тесты геометрии фото и кодов языка. */
class AvatarGeometryTest {
    /** Квадрат берётся по центру короткой стороны. */
    @Test
    fun centerSquareUsesShortSide() {
        // Тогда: горизонтальная, вертикальная и квадратная картинки.
        assertEquals(Triple(500, 0, 1000), AvatarGeometry.centerSquare(2000, 1000))
        assertEquals(Triple(0, 250, 500), AvatarGeometry.centerSquare(500, 1000))
        assertEquals(Triple(0, 0, 512), AvatarGeometry.centerSquare(512, 512))
    }

    /** Шаг уменьшения — степень двойки, при которой квадрат не меньше стороны сервера. */
    @Test
    fun sampleSizeKeepsEnoughPixels() {
        // Тогда: 4000 px дают 4 (1000 ≥ 512), а 600 px — без уменьшения.
        assertEquals(4, AvatarGeometry.sampleSize(4000, 3000))
        assertEquals(1, AvatarGeometry.sampleSize(600, 600))
        assertEquals(1, AvatarGeometry.sampleSize(100, 100))
    }

    /** Пределы и качества как на iOS. */
    @Test
    fun limitsMatchIos() {
        // Тогда: сторона, предел и убывающие качества.
        assertEquals(512, AvatarGeometry.SIDE)
        assertEquals(200 * 1024, AvatarGeometry.MAX_BYTES)
        assertEquals(listOf(85, 70, 55, 40, 25), AvatarGeometry.QUALITIES)
        assertTrue(AvatarGeometry.QUALITIES.zipWithNext().all { (high, low) -> high > low })
    }

    /** Старые коды Java приводятся к современным. */
    @Test
    fun interfaceLanguageNormalizesLegacyCodes() {
        // Тогда: иврит, обычный язык и китайское письмо; язык вне списка переводчика — английский.
        assertEquals("he", InterfaceLanguage.code(locale("iw")))
        assertEquals("en", InterfaceLanguage.code(locale("in")))
        assertEquals("en", InterfaceLanguage.code(locale("fa")))
        assertEquals("ru", InterfaceLanguage.code(Locale.forLanguageTag("ru-RU")))
        assertEquals("zh", InterfaceLanguage.code(Locale.forLanguageTag("zh-Hans-CN")))
        assertEquals("en", InterfaceLanguage.code(Locale.ROOT))
    }

    /** Локаль по языку: конструктор Locale устарел, а сборщик не меняет код на современный. */
    private fun locale(language: String): Locale = Locale.Builder().setLanguage(language).build()
}
