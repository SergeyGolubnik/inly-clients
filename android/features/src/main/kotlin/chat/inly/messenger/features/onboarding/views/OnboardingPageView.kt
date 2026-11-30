/*
 * OnboardingPageView.kt
 * Inly Android · Онбординг · Подвью
 *
 * Что делает: одна страница онбординга — рисунок заданной стороны, заголовок и текст; прокручивается на малых
 * экранах и при крупном шрифте.
 * Зачем: рисунок декоративный (кит скрывает его от TalkBack); внизу оставлено место под точки страниц.
 * Связи: OnboardingPager, OnboardingPage и его Display, InlyOnboardingArtwork, InlyHeroTitle. Аналог на iOS —
 * OnboardingPageView.swift.
 */

package chat.inly.messenger.features.onboarding.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.designsystem.components.content.InlyOnboardingArtwork
import chat.inly.messenger.designsystem.components.layout.inlyReadableWidth
import chat.inly.messenger.designsystem.components.text.InlyHeroTitle
import chat.inly.messenger.designsystem.components.text.InlyHeroTitleStyle
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.onboarding.model.OnboardingPage
import chat.inly.messenger.features.onboarding.presentation.scene
import chat.inly.messenger.features.onboarding.presentation.text
import chat.inly.messenger.features.onboarding.presentation.title

/** Страница онбординга: рисунок стороной `side`, заголовок и текст. */
@Composable
internal fun OnboardingPageView(page: OnboardingPage, side: Dp, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = InlySpacing.screen)
            // Место под точки страниц поверх низа страницы.
            .padding(bottom = InlySpacing.pageDotsInset)
            .inlyReadableWidth(),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        InlyOnboardingArtwork(scene = page.scene(), side = side, modifier = Modifier.padding(top = InlySpacing.s))
        InlyHeroTitle(
            title = page.title().resolve(),
            subtitle = page.text().resolve(),
            style = InlyHeroTitleStyle.PAGE,
        )
    }
}

@InlyPreviews
@Composable
private fun OnboardingPageViewPreview() {
    InlyPreviewSurface {
        OnboardingPageView(page = OnboardingPage.PEOPLE, side = InlySize.illustrationMin)
    }
}
