/*
 * OnboardingState.kt
 * Inly Android · Services · Онбординг
 *
 * Что делает: описывает состояние онбординга: показан ли он раньше и открыт ли сейчас.
 * Зачем: корень приложения выбирает по нему первый экран и не мигает вкладками, пока отметка читается с диска.
 * Связи: отдаёт OnboardingService; читает RootViewModel в :app.
 */

package chat.inly.messenger.services.onboarding

/**
 * Состояние онбординга.
 *
 * @property isSeen онбординг пройден или пропущен раньше; `null` — отметка ещё читается с диска.
 * @property isPresented показывать ли онбординг сейчас.
 */
public data class OnboardingState(val isSeen: Boolean? = null, val isPresented: Boolean = false)
