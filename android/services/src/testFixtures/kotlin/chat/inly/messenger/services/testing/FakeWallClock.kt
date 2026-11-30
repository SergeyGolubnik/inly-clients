/*
 * FakeWallClock.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: календарные часы, которые тест ставит и двигает сам.
 * Зачем: паузы в дни (второй показ листа уведомлений через три дня, 90 дней между запросами оценки, суточная досылка
 * профиля) проверяются без ожидания.
 * Связи: подменяет WallClock; боевая реализация — SystemWallClock.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.core.util.WallClock

/**
 * Управляемые календарные часы.
 *
 * @property seconds текущее время, секунды с 1970; тест может задать его напрямую.
 */
public class FakeWallClock(public var seconds: Long = START_SECONDS) : WallClock {
    /** Текущее время. */
    override fun nowEpochSeconds(): Long = seconds

    /** Сдвигает часы вперёд на [days] суток и [extraSeconds] секунд. */
    public fun advanceDays(days: Long, extraSeconds: Long = 0L) {
        seconds += days * SECONDS_IN_DAY + extraSeconds
    }

    /** Постоянные значения часов. */
    public companion object {
        /** Время на старте: 2026-10-02 12:00 UTC. */
        public const val START_SECONDS: Long = 1_790_942_400L

        /** Секунд в сутках. */
        public const val SECONDS_IN_DAY: Long = 86_400L
    }
}
