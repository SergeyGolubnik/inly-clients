/*
 * FakeClock.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: часы, время которых двигает сам тест.
 * Зачем: тесты длительностей не ждут по-настоящему и дают один и тот же результат.
 * Связи: подменяет Clock из :core в тестах :services и, позже, ViewModel в :features.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.core.util.Clock

/**
 * Управляемые часы.
 *
 * @property nanos текущее время в наносекундах; тест может задать его напрямую.
 * @property stepMillis на сколько миллисекунд часы уходят вперёд после каждого чтения — так «проходит» время
 * между двумя замерами в проверяемом коде.
 */
public class FakeClock(
    public var nanos: Long = 0L,
    public var stepMillis: Long = 0L,
) : Clock {
    /** Отдаёт текущее время и сдвигает часы на шаг. */
    override fun nowNanos(): Long {
        // Время на момент чтения: его и получает вызывающий код.
        val now = nanos
        nanos += stepMillis * Clock.NANOS_IN_MILLI
        return now
    }
}
