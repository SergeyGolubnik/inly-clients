/*
 * LaunchOptions.kt
 * Inly Android · Core · Контракт с UI-тестами
 *
 * Что делает: отвечает, передан ли отладочный флаг при запуске приложения.
 * Зачем: сервисы спрашивают флаги через интерфейс и не знают про интент; в магазинной сборке реализация пустая,
 * в тестах — любая лямбда.
 * Связи: реализации — DebugLaunchOptions и ReleaseLaunchOptions в :app; флаги — LaunchOption.
 */

package chat.inly.messenger.core.contracts

/** Флаги, с которыми запущено приложение. */
public fun interface LaunchOptions {
    /** Передан ли флаг [option] при запуске. */
    public fun isPresent(option: LaunchOption): Boolean

    /** Готовые наборы флагов. */
    public companion object {
        /** Ни одного флага: обычный запуск и магазинная сборка. */
        public val NONE: LaunchOptions = LaunchOptions { false }
    }
}
