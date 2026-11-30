/*
 * SystemWallClock.kt
 * Inly Android · Core · Утилиты
 *
 * Что делает: отдаёт календарное время по системным часам телефона.
 * Зачем: боевая реализация WallClock для дат, которые хранятся между запусками.
 * Связи: создаёт ServicesConfig по умолчанию; потребители получают её как WallClock через конструктор.
 */

package chat.inly.messenger.core.util

/** Боевые календарные часы на `System.currentTimeMillis()`. */
public class SystemWallClock : WallClock {
    /** Секунды с 1970 года по системным часам. */
    override fun nowEpochSeconds(): Long = System.currentTimeMillis() / MILLIS_IN_SECOND

    /** Постоянные значения часов. */
    private companion object {
        /** Миллисекунд в секунде. */
        const val MILLIS_IN_SECOND = 1_000L
    }
}
