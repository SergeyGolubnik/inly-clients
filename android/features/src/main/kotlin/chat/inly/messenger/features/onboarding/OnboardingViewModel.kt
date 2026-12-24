/*
 * OnboardingViewModel.kt
 * Inly Android · Онбординг · ViewModel
 *
 * Что делает: ведёт онбординг: текущая страница, «Далее» / «Начать», «Пропустить»; завершение запоминает
 * OnboardingService.
 * Зачем: логика экрана — не в экране (MVVM). При первом запуске онбординг закрывает корень приложения по
 * состоянию сервиса; когда инструкция открыта из настроек, экран закрывается по событию `isFinished`.
 * Связи: OnboardingScreen, OnboardingUiState, OnboardingService; создаёт InlyViewModelFactory в :app.
 * Аналог на iOS — OnboardingViewModel.swift.
 */

package chat.inly.messenger.features.onboarding

import androidx.lifecycle.ViewModel
import chat.inly.messenger.features.onboarding.model.OnboardingPage
import chat.inly.messenger.services.onboarding.OnboardingService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * ViewModel онбординга.
 *
 * @property onboarding сервис онбординга: отметка «показан».
 * @param initialPage страница, с которой начать.
 */
public class OnboardingViewModel(
    private val onboarding: OnboardingService,
    initialPage: OnboardingPage = OnboardingPage.PEOPLE,
) : ViewModel() {
    /** Изменяемое состояние; наружу отдаётся только для чтения. */
    private val _uiState = MutableStateFlow(OnboardingUiState(index = OnboardingPage.entries.indexOf(initialPage)))

    /** Состояние экрана. */
    public val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    /** Страницу перелистнули жестом. */
    public fun onPageChange(index: Int) {
        _uiState.update { it.copy(index = index.coerceIn(0, it.pages.lastIndex)) }
    }

    /** «Далее»: следующая страница; на последней — «Начать», онбординг завершается. */
    public fun onNextClick() {
        if (_uiState.value.isLast) {
            finish(skipped = false)
        } else {
            _uiState.update { it.copy(index = it.index + 1) }
        }
    }

    /**
     * «Пропустить»: онбординг завершается с любой страницы. При первом показе [offersRestore] сначала последняя
     * страница: восстановление и перенос есть только там, позже к ним не вернуться (ERR-0383).
     */
    public fun onSkipClick(offersRestore: Boolean = false) {
        if (offersRestore && !_uiState.value.isLast) {
            _uiState.update { it.copy(index = it.pages.lastIndex) }
        } else {
            finish(skipped = true)
        }
    }

    /** Экран обработал событие «онбординг закончен». */
    public fun onFinishHandled() {
        _uiState.update { it.copy(isFinished = false) }
    }

    /** Онбординг пройден или пропущен: запомнить и сообщить экрану. */
    private fun finish(skipped: Boolean) {
        onboarding.finish(skipped)
        _uiState.update { it.copy(isFinished = true) }
    }
}
