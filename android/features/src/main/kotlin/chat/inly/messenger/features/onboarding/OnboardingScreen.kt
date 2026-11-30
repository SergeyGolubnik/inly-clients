/*
 * OnboardingScreen.kt
 * Inly Android · Онбординг
 *
 * Что делает: иллюстрированная инструкция из четырёх страниц — панель «Пропустить», листалка страниц и кнопка
 * «Далее» / «Начать».
 * Зачем: показывается один раз при первом запуске и снова из настроек («Как пользоваться приложением»); тексты —
 * из ресурсов на шести языках, в рисунках текста нет. Экран — только композиция подвью.
 * Связи: OnboardingViewModel, OnboardingUiState, OnboardingTopBar, OnboardingPager; показывает корень приложения
 * (AppRoot в :app). Аналог на iOS — OnboardingScreen.swift.
 */

package chat.inly.messenger.features.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.contracts.TestTags
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.layout.inlyReadableWidth
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.onboarding.preview.OnboardingPreviewData
import chat.inly.messenger.features.onboarding.views.OnboardingPager
import chat.inly.messenger.features.onboarding.views.OnboardingTopBar

/**
 * Экран онбординга. `onDone` вызывается, когда онбординг пройден или пропущен: им закрывается лист, если
 * инструкция открыта из настроек; при первом запуске экран убирает корень приложения сам.
 */
@Composable
public fun OnboardingScreen(viewModel: OnboardingViewModel, modifier: Modifier = Modifier, onDone: () -> Unit = {}) {
    // Состояние экрана; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Разовое событие «закончен»: сообщить наружу и погасить.
    LaunchedEffect(state.isFinished) {
        if (state.isFinished) {
            onDone()
            viewModel.onFinishHandled()
        }
    }
    OnboardingContent(
        state = state,
        onPageChange = viewModel::onPageChange,
        onNext = viewModel::onNextClick,
        onSkip = viewModel::onSkipClick,
        modifier = modifier,
    )
}

/** Содержимое онбординга без логики: панель, страницы и главная кнопка на фоне экрана. */
@Composable
internal fun OnboardingContent(
    state: OnboardingUiState,
    onPageChange: (Int) -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(InlyTheme.colors.screenBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        OnboardingTopBar(onSkip = onSkip)
        OnboardingPager(
            pages = state.pages,
            index = state.index,
            onPageChange = onPageChange,
            modifier = Modifier.weight(1f),
        )
        InlyPrimaryButton(
            title = state.primaryTitle.resolve(),
            onClick = onNext,
            modifier = Modifier
                .padding(horizontal = InlySpacing.screen)
                .padding(bottom = InlySpacing.screen)
                .inlyReadableWidth()
                .testTag(TestTags.ONBOARDING_NEXT),
            size = InlyButtonSize.TALL,
        )
    }
}

@InlyPreviews
@Composable
private fun OnboardingScreenPreview() {
    InlyTheme {
        OnboardingScreen(viewModel = viewModel { OnboardingViewModel(OnboardingPreviewData.service) })
    }
}

@InlyPreviews
@Composable
private fun OnboardingLastPagePreview() {
    InlyTheme {
        OnboardingContent(state = OnboardingPreviewData.lastPage, onPageChange = {}, onNext = {}, onSkip = {})
    }
}
