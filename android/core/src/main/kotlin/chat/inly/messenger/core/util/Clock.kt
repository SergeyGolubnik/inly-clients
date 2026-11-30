/*
 * Clock.kt
 * Inly Android · Core · Утилиты
 *
 * Что делает: описывает часы приложения — источник монотонного времени.
 * Зачем: настенные часы скачут при переводе и синхронизации, длительности по ним считать нельзя (урок iOS);
 * через интерфейс тесты подставляют свои часы и не ждут по-настоящему.
 * Связи: реализация — MonotonicClock; в тестах — FakeClock из testFixtures модуля :services.
 */

package chat.inly.messenger.core.util

/** Часы приложения: только монотонное время. */
public interface Clock {
    /** Наносекунды монотонных часов с загрузки устройства, включая время сна. */
    public fun nowNanos(): Long

    /** То же в миллисекундах — для длительностей, которым не нужна точность выше. */
    public fun nowMillis(): Long = nowNanos() / NANOS_IN_MILLI

    /** Константы часов. */
    public companion object {
        /** Сколько наносекунд в одной миллисекунде. */
        public const val NANOS_IN_MILLI: Long = 1_000_000L
    }
}
