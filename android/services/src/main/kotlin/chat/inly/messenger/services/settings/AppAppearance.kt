/*
 * AppAppearance.kt
 * Inly Android · Services · Настройки
 *
 * Что делает: перечисляет варианты темы оформления: как в системе, светлая, тёмная.
 * Зачем: владелец, 16.10 iOS — пользователь выбирает тему в Настройках; `wire` — данные пользователя в хранилище и те
 * же значения, что у iOS `AppAppearance.rawValue`, не менять.
 * Связи: AppearanceSettings (хранит выбор), MainActivity (тема кита), раздел «Оформление» Настроек (подписи — в
 * :features). Аналог на iOS — AppAppearance.swift.
 */

package chat.inly.messenger.services.settings

/**
 * Тема оформления.
 *
 * @property wire значение в хранилище, как `rawValue` iOS.
 */
public enum class AppAppearance(public val wire: String) {
    /** Как в системе (по умолчанию). */
    SYSTEM("system"),

    /** Светлая. */
    LIGHT("light"),

    /** Тёмная. */
    DARK("dark"),
    ;

    /**
     * Тёмная ли тема при выбранном варианте; [systemIsDark] — тема системы (нужна только варианту «как в системе»).
     */
    public fun isDark(systemIsDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemIsDark
        LIGHT -> false
        DARK -> true
    }

    /** Разбор значения из хранилища. */
    public companion object {
        /** Вариант по значению [wire]; нет записи или неизвестное значение — «как в системе». */
        public fun fromWire(wire: String?): AppAppearance = entries.firstOrNull { it.wire == wire } ?: SYSTEM
    }
}
