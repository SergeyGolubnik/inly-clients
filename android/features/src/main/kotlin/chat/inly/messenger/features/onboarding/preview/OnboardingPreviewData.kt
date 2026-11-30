/*
 * OnboardingPreviewData.kt
 * Inly Android · Онбординг · Данные превью
 *
 * Что делает: хранит данные онбординга для превью студии: состояния первой и последней страницы и сервис
 * онбординга без хранилища.
 * Зачем: превью не ходят в сервисы и хранилище (.tech/conventions.md §11); в боевом коде эти данные не
 * используются (правило R6).
 * Связи: превью OnboardingScreen и подвью онбординга.
 */

package chat.inly.messenger.features.onboarding.preview

import chat.inly.messenger.features.onboarding.OnboardingUiState
import chat.inly.messenger.features.onboarding.model.OnboardingPage
import chat.inly.messenger.services.onboarding.OnboardingService
import chat.inly.messenger.services.onboarding.OnboardingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Данные онбординга для превью. */
internal object OnboardingPreviewData {
    /** Сервис онбординга для превью экрана целиком: первый запуск, ничего не запоминает. */
    val service: OnboardingService = object : OnboardingService {
        /** Первый запуск: онбординг открыт. */
        override val state: StateFlow<OnboardingState> =
            MutableStateFlow(OnboardingState(isSeen = false, isPresented = true))

        /** В превью завершение ничего не делает. */
        override fun finish(skipped: Boolean) = Unit
    }

    /** Первая страница: кнопка «Далее». */
    val firstPage: OnboardingUiState = OnboardingUiState()

    /** Последняя страница: кнопка «Начать». */
    val lastPage: OnboardingUiState = OnboardingUiState(index = OnboardingPage.entries.lastIndex)
}
