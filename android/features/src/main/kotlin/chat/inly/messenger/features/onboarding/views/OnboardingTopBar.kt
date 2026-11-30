/*
 * OnboardingTopBar.kt
 * Inly Android · Онбординг · Подвью
 *
 * Что делает: верхняя панель онбординга — тихая кнопка «Пропустить» справа.
 * Зачем: пропустить инструкцию можно с любой страницы; метка `onboardingSkip` нужна UI-тестам.
 * Связи: OnboardingScreen, InlyQuietButton, TestTags. Аналог на iOS — OnboardingTopBar.swift.
 */

package chat.inly.messenger.features.onboarding.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.TestTags
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Панель с кнопкой «Пропустить». */
@Composable
internal fun OnboardingTopBar(onSkip: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = InlySpacing.xxl)
            .padding(top = InlySpacing.l),
        horizontalArrangement = Arrangement.End,
    ) {
        InlyQuietButton(
            title = stringResource(R.string.onboarding_action_skip),
            onClick = onSkip,
            modifier = Modifier.testTag(TestTags.ONBOARDING_SKIP),
        )
    }
}

@InlyPreviews
@Composable
private fun OnboardingTopBarPreview() {
    InlyPreviewSurface {
        OnboardingTopBar(onSkip = {})
    }
}
