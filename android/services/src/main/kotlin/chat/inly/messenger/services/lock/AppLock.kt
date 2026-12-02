/*
 * AppLock.kt
 * Inly Android · Services · Блокировка
 *
 * Что делает: описывает блокировку приложения кодом-паролем и биометрией: настройки, состояние «заблокировано»,
 * проверку кода с паузой после неверных попыток и реакцию на уход приложения в фон.
 * Зачем: переписка на телефоне закрыта от того, кто взял его в руки (C-0047, ADR-066); всё локально, сервер не знает.
 * Связи: реализация — LocalAppLock; читают MainActivity (экран блокировки, «Недавние»), SettingsViewModel
 * (раздел «Конфиденциальность»), AppLockViewModel. Аналог на iOS — AppLock.swift.
 */

package chat.inly.messenger.services.lock

import kotlinx.coroutines.flow.StateFlow

/** Длина кода-пароля (ADR-066, как на iOS). */
public const val APP_LOCK_PIN_LENGTH: Int = 4

/**
 * Через сколько после ухода в фон приложение блокируется.
 *
 * @property seconds секунд в фоне до блокировки.
 * @property wire значение на диске (как на iOS).
 */
public enum class AppLockTimeout(public val seconds: Long, public val wire: String) {
    /** Сразу. */
    IMMEDIATE(0, "immediate"),

    /** Через минуту (по умолчанию). */
    MINUTE(60, "1m"),

    /** Через 5 минут. */
    FIVE_MINUTES(300, "5m"),

    /** Через час. */
    HOUR(3_600, "1h"),
    ;

    /** Значение по строке хранения. */
    public companion object {
        /** Вариант по [wire]; чужое или пустое — минута. */
        public fun fromWire(wire: String?): AppLockTimeout = entries.firstOrNull { it.wire == wire } ?: MINUTE
    }
}

/**
 * Настройки блокировки.
 *
 * @property enabled код-пароль задан.
 * @property biometric разблокировка отпечатком или лицом.
 * @property timeout автоблокировка после ухода в фон.
 */
public data class AppLockSettings(
    val enabled: Boolean = false,
    val biometric: Boolean = false,
    val timeout: AppLockTimeout = AppLockTimeout.MINUTE,
)

/** Итог проверки кода. */
public sealed interface PinCheck {
    /** Код верный: приложение разблокировано. */
    public data object Ok : PinCheck

    /**
     * Код неверный.
     *
     * @property attemptsLeft попыток до паузы.
     */
    public data class Wrong(val attemptsLeft: Int) : PinCheck

    /**
     * Ввод на паузе.
     *
     * @property untilMillis конец паузы (время на стене, мс).
     */
    public data class Paused(val untilMillis: Long) : PinCheck
}

/** Блокировка приложения кодом-паролем. */
public interface AppLock {
    /** Настройки блокировки. */
    public val settings: StateFlow<AppLockSettings>

    /** Приложение заблокировано: поверх интерфейса — экран кода. */
    public val locked: StateFlow<Boolean>

    /** Задаёт новый код [pin] (4 цифры) и включает блокировку; приложение не блокирует. */
    public suspend fun setPin(pin: String)

    /** Выключает блокировку и стирает код. */
    public fun disable()

    /** Включает или выключает разблокировку биометрией. */
    public fun setBiometric(enabled: Boolean)

    /** Меняет время автоблокировки. */
    public fun setTimeout(timeout: AppLockTimeout)

    /** Проверяет код [pin]; верный — снимает блокировку и сбрасывает счётчик попыток. */
    public suspend fun check(pin: String): PinCheck

    /** До какого времени (мс на стене) ввод на паузе; `null` — не на паузе. */
    public fun pausedUntil(): Long?

    /** Биометрия подтверждена: снимает блокировку. */
    public fun unlockWithBiometric()

    /** Приложение ушло в фон: запоминает время. */
    public fun movedToBackground()

    /** Приложение снова на виду: блокирует, если прошло время автоблокировки. */
    public fun movedToForeground()
}
