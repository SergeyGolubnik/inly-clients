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
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.TestTags
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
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
 * `onRestore` — «У меня есть резервная фраза» на последней странице; `null` — кнопки нет (инструкция из Настроек).
 * `onTransfer` — «Перенести с другого телефона» на последней странице; `null` — кнопки нет (C-0065).
 */
@Composable
public fun OnboardingScreen(
    viewModel: OnboardingViewModel,
    modifier: Modifier = Modifier,
    onDone: () -> Unit = {},
    onRestore: (() -> Unit)? = null,
    onTransfer: (() -> Unit)? = null,
) {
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
        onSkip = { viewModel.onSkipClick(offersRestore = onRestore != null || onTransfer != null) },
        modifier = modifier,
        onRestore = onRestore,
        onTransfer = onTransfer,
    )
}

/**
 * Содержимое онбординга без логики: панель, страницы, главная кнопка, «У меня есть резервная фраза» и «Перенести с
 * другого телефона».
 */
@Composable
internal fun OnboardingContent(
    state: OnboardingUiState,
    onPageChange: (Int) -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    onRestore: (() -> Unit)? = null,
    onTransfer: (() -> Unit)? = null,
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
                .padding(bottom = if (onRestore == null && onTransfer == null) InlySpacing.screen else InlySpacing.s)
                .inlyReadableWidth()
                .testTag(TestTags.ONBOARDING_NEXT),
            size = InlyButtonSize.TALL,
        )
        // Восстановление учётной записи: только на последней странице первого показа (C-0050, ADR-069).
        if (onRestore != null && state.isLast) {
            InlyQuietButton(
                title = stringResource(R.string.onboarding_restore),
                onClick = onRestore,
                modifier = Modifier
                    .padding(horizontal = InlySpacing.screen)
                    .padding(bottom = if (onTransfer == null) InlySpacing.screen else InlySpacing.s)
                    .inlyReadableWidth(),
            )
        }
        // Перенос со старого телефона: тут же, на последней странице (C-0065, ADR-070).
        if (onTransfer != null && state.isLast) {
            InlyQuietButton(
                title = stringResource(R.string.transfer_onboarding),
                onClick = onTransfer,
                modifier = Modifier
                    .padding(horizontal = InlySpacing.screen)
                    .padding(bottom = InlySpacing.screen)
                    .inlyReadableWidth(),
            )
        }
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
