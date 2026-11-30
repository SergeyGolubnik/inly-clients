/*
 * OnboardingUiState.kt
 * Inly Android · Онбординг · Состояние
 *
 * Что делает: описывает состояние экрана онбординга: страницы, номер текущей, подпись главной кнопки и разовое
 * событие «онбординг закончен».
 * Зачем: экран рисует состояние и ничего не решает сам (MVVM, .tech/conventions.md §2).
 * Связи: создаёт OnboardingViewModel; рисует OnboardingScreen.
 */

package chat.inly.messenger.features.onboarding

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.onboarding.model.OnboardingPage
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/**
 * Состояние онбординга.
 *
 * @property pages страницы по порядку.
 * @property index номер текущей страницы.
 * @property isFinished разовое событие: онбординг пройден или пропущен; экран гасит его вызовом
 * `onFinishHandled()`.
 */
@Immutable
public data class OnboardingUiState(
    val pages: ImmutableList<OnboardingPage> = OnboardingPage.entries.toImmutableList(),
    val index: Int = 0,
    val isFinished: Boolean = false,
) {
    /** Текущая страница — последняя. */
    val isLast: Boolean
        get() = index >= pages.lastIndex

    /** Подпись главной кнопки: «Далее» или «Начать» на последней странице. */
    val primaryTitle: UiText
        get() = UiText.Res(if (isLast) R.string.onboarding_action_start else R.string.common_action_next)
}
