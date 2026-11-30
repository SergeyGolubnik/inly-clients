/*
 * CallWarning.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: предупреждение сервера о конце звонка: за сколько секунд и какого вида.
 * Зачем: экран показывает баннер «Баланс заканчивается» или «Скоро предел звонка» (ADR-0028/0032 iOS: сервер
 * предупреждает за 60 с).
 * Связи: часть CallState; создаёт LiveCallEngine из CallSignal.Warning; показывает CallViewModel.
 */

package chat.inly.messenger.services.call

/**
 * Предупреждение сервера.
 *
 * @property kind вид предупреждения.
 * @property secondsLeft сколько секунд осталось.
 */
public data class CallWarning(val kind: Kind, val secondsLeft: Int) {
    /** Вид предупреждения. */
    public enum class Kind {
        /** Скоро предел длительности или защита бесплатных звонков. */
        LIMIT,
    }
}
