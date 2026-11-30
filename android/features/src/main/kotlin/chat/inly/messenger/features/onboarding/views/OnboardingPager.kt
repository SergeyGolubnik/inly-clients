/*
 * OnboardingPager.kt
 * Inly Android · Онбординг · Подвью
 *
 * Что делает: листалка страниц онбординга с точками внизу; для каждой страницы считает сторону рисунка по её
 * высоте и размеру шрифта системы.
 * Зачем: экран только собирает панель, листалку и кнопку; номер страницы живёт в OnboardingViewModel. Рисунок
 * верстается в 300 dp и уменьшается на коротких экранах и при крупном шрифте, где место нужно тексту (аудит iOS
 * 19.09).
 * Связи: OnboardingScreen, OnboardingPageView, InlyPager. Аналог на iOS — OnboardingPager.swift.
 */

package chat.inly.messenger.features.onboarding.views

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import chat.inly.messenger.designsystem.components.layout.InlyPager
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyScale
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.features.onboarding.model.OnboardingPage
import chat.inly.messenger.features.onboarding.preview.OnboardingPreviewData
import kotlinx.collections.immutable.ImmutableList

/** Листалка страниц онбординга. */
@Composable
internal fun OnboardingPager(
    pages: ImmutableList<OnboardingPage>,
    index: Int,
    onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Крупный шрифт системы: рисунок уступает место тексту.
    val isLargeFont = LocalDensity.current.fontScale >= InlyScale.largeFont
    InlyPager(
        pageCount = pages.size,
        currentPage = index,
        onPageChange = onPageChange,
        modifier = modifier,
    ) { page, pageHeight ->
        OnboardingPageView(page = pages[page], side = illustrationSide(pageHeight, isLargeFont))
    }
}

/**
 * Сторона рисунка: доля высоты страницы, не меньше минимальной и не больше 300 dp (при крупном шрифте — не
 * больше 200 dp).
 */
internal fun illustrationSide(pageHeight: Dp, isLargeFont: Boolean): Dp {
    // Верхний предел стороны рисунка.
    val cap = if (isLargeFont) InlySize.illustrationLargeFontCap else InlySize.illustrationCanvas
    return (pageHeight * InlySize.illustrationHeightFactor).coerceIn(InlySize.illustrationMin, cap)
}

@InlyPreviews
@Composable
private fun OnboardingPagerPreview() {
    InlyPreviewSurface {
        OnboardingPager(
            pages = OnboardingPreviewData.firstPage.pages,
            index = 0,
            onPageChange = {},
            modifier = Modifier.height(InlySize.illustrationCanvas + InlySize.illustrationCanvas),
        )
    }
}
