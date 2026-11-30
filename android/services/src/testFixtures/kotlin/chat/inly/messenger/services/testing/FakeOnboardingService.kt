/*
 * FakeOnboardingService.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: ведёт показ онбординга в памяти и считает его завершения.
 * Зачем: ViewModel онбординга и корня приложения проверяются без DataStore.
 * Связи: подменяет OnboardingService; боевая реализация — StoredOnboardingService.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.onboarding.OnboardingService
import chat.inly.messenger.services.onboarding.OnboardingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Онбординг в памяти.
 *
 * @param initial состояние на старте; по умолчанию — первый запуск, онбординг открыт.
 */
public class FakeOnboardingService(
    initial: OnboardingState = OnboardingState(isSeen = false, isPresented = true),
) : OnboardingService {
    /** Изменяемое состояние; тест может задать его напрямую. */
    public val mutableState: MutableStateFlow<OnboardingState> = MutableStateFlow(initial)

    /** Показан ли онбординг раньше и открыт ли он сейчас. */
    override val state: StateFlow<OnboardingState> = mutableState

    /** Сколько раз онбординг завершили (прошли или пропустили). */
    public var finishCount: Int = 0
        private set

    /** Каким путём завершён последний раз: `true` — «Пропустить». */
    public var lastSkipped: Boolean? = null
        private set

    /** Запоминает завершение и закрывает онбординг. */
    override fun finish(skipped: Boolean) {
        finishCount += 1
        lastSkipped = skipped
        mutableState.update { it.copy(isSeen = true, isPresented = false) }
    }
}
