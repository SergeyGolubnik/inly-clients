/*
 * OnboardingIllustrationTest.kt
 * Inly Android · Онбординг · Тесты размера рисунка
 *
 * Что делает: проверяет сторону рисунка страницы онбординга: доля высоты страницы в пределах от минимальной до
 * 300 dp, при крупном шрифте — до 200 dp.
 * Зачем: на коротких экранах и при крупном шрифте место нужно тексту (аудит iOS 19.09); рисунок не должен
 * вытеснить заголовок за экран.
 * Связи: проверяет `illustrationSide` из OnboardingPager.kt; пределы — токены InlySize.
 */

package chat.inly.messenger.features.onboarding

import androidx.compose.ui.unit.dp
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.features.onboarding.views.illustrationSide
import org.junit.Assert.assertEquals
import org.junit.Test

/** Тесты стороны рисунка. */
class OnboardingIllustrationTest {
    /** На высокой странице рисунок упирается в верхний предел: 300 dp, при крупном шрифте — 200 dp. */
    @Test
    fun tallPageIsCapped() {
        // Дано: страница, доля высоты которой больше полного рисунка.
        val tall = InlySize.illustrationCanvas / InlySize.illustrationHeightFactor + InlySize.illustrationCanvas

        // Когда и тогда: сторона равна пределу для своего размера шрифта.
        assertEquals(InlySize.illustrationCanvas, illustrationSide(tall, isLargeFont = false))
        assertEquals(InlySize.illustrationLargeFontCap, illustrationSide(tall, isLargeFont = true))
    }

    /** На короткой странице рисунок не меньше минимального. */
    @Test
    fun shortPageKeepsMinimum() {
        // Дано: страница, доля высоты которой меньше минимального рисунка.
        val short = InlySize.illustrationMin

        // Когда и тогда: сторона — минимальная при любом шрифте.
        assertEquals(InlySize.illustrationMin, illustrationSide(short, isLargeFont = false))
        assertEquals(InlySize.illustrationMin, illustrationSide(short, isLargeFont = true))
    }

    /** Между пределами сторона — доля высоты страницы. */
    @Test
    fun middlePageUsesHeightShare() {
        // Дано: высота, при которой доля попадает между минимумом и пределом крупного шрифта.
        val side = (InlySize.illustrationMin + InlySize.illustrationLargeFontCap) / 2
        val height = side / InlySize.illustrationHeightFactor

        // Когда и тогда: сторона равна доле высоты (с точностью до округления деления).
        assertEquals(side.value, illustrationSide(height, isLargeFont = false).value, 0.01.dp.value)
        assertEquals(side.value, illustrationSide(height, isLargeFont = true).value, 0.01.dp.value)
    }
}
