/*
 * OnboardingService.kt
 * Inly Android · Services · Онбординг
 *
 * Что делает: описывает сервис онбординга: решает, показывать ли иллюстрированную инструкцию при запуске, и
 * запоминает, что она показана.
 * Зачем: инструкция показывается один раз при первом запуске, потом — из настроек (владелец, 19.09, правило iOS);
 * скриншоты и UI-тесты её не видят.
 * Связи: реализация — StoredOnboardingService; экран — OnboardingScreen в :features; корень приложения показывает
 * его по `state.isPresented`. Аналог на iOS — OnboardingService.swift.
 */

package chat.inly.messenger.services.onboarding

import kotlinx.coroutines.flow.StateFlow

/** Показ онбординга: один раз при первом запуске. Команды вызываются с главного потока. */
public interface OnboardingService {
    /** Показан ли онбординг раньше и открыт ли он сейчас. */
    public val state: StateFlow<OnboardingState>

    /**
     * Онбординг пройден или пропущен: запомнить и закрыть. [skipped] — закрыт кнопкой «Пропустить», а не последним
     * шагом; первое завершение уходит в аналитику (`onboarding_completed`).
     */
    public fun finish(skipped: Boolean = false)
}
