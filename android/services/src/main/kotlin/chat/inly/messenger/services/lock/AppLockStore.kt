/*
 * AppLockStore.kt
 * Inly Android · Services · Блокировка
 *
 * Что делает: хранит запись блокировки (настройки, соль и хеш кода, счётчик неверных попыток, конец паузы) в
 * SharedPreferences приложения; читает синхронно.
 * Зачем: при холодном старте экран блокировки должен встать до первого кадра интерфейса — асинхронный DataStore
 * успел бы показать переписку (ADR-066).
 * Связи: LocalAppLock; в тестах — запись в памяти.
 */

package chat.inly.messenger.services.lock

import android.content.Context
import android.content.SharedPreferences

/**
 * Запись блокировки на диске.
 *
 * @property settings настройки.
 * @property salt соль кода (Base64), пусто — кода нет.
 * @property hash хеш кода (Base64).
 * @property iterations итераций PBKDF2 у этого хеша.
 * @property failures неверных попыток подряд.
 * @property pausedUntil конец паузы ввода, мс на стене; 0 — нет паузы.
 */
internal data class AppLockRecord(
    val settings: AppLockSettings = AppLockSettings(),
    val salt: String = "",
    val hash: String = "",
    val iterations: Int = PinHasher.ITERATIONS,
    val failures: Int = 0,
    val pausedUntil: Long = 0,
)

/** Хранилище записи блокировки. */
internal interface AppLockStore {
    /** Читает запись; нет записи — значения по умолчанию. */
    fun read(): AppLockRecord

    /** Пишет запись целиком. */
    fun write(record: AppLockRecord)
}

/**
 * Запись блокировки в SharedPreferences `app_lock`.
 *
 * @property prefs файл настроек блокировки.
 */
internal class PreferencesAppLockStore(private val prefs: SharedPreferences) : AppLockStore {
    /** Хранилище над файлом `app_lock` контекста [context]. */
    constructor(context: Context) : this(context.getSharedPreferences(FILE, Context.MODE_PRIVATE))

    override fun read(): AppLockRecord = AppLockRecord(
        settings = AppLockSettings(
            enabled = prefs.getBoolean(ENABLED, false),
            biometric = prefs.getBoolean(BIOMETRIC, false),
            timeout = AppLockTimeout.fromWire(prefs.getString(TIMEOUT, null)),
        ),
        salt = prefs.getString(SALT, null).orEmpty(),
        hash = prefs.getString(HASH, null).orEmpty(),
        iterations = prefs.getInt(ITERATIONS, PinHasher.ITERATIONS),
        failures = prefs.getInt(FAILURES, 0),
        pausedUntil = prefs.getLong(PAUSED_UNTIL, 0),
    )

    override fun write(record: AppLockRecord) {
        // Запись должна пережить мгновенное закрытие процесса после ввода кода.
        prefs.edit().apply {
            putBoolean(ENABLED, record.settings.enabled)
            putBoolean(BIOMETRIC, record.settings.biometric)
            putString(TIMEOUT, record.settings.timeout.wire)
            putString(SALT, record.salt)
            putString(HASH, record.hash)
            putInt(ITERATIONS, record.iterations)
            putInt(FAILURES, record.failures)
            putLong(PAUSED_UNTIL, record.pausedUntil)
        }.commit()
    }

    /** Имена файла и ключей. */
    private companion object {
        const val FILE = "app_lock"
        const val ENABLED = "enabled"
        const val BIOMETRIC = "biometric"
        const val TIMEOUT = "timeout"
        const val SALT = "salt"
        const val HASH = "hash"
        const val ITERATIONS = "iterations"
        const val FAILURES = "failures"
        const val PAUSED_UNTIL = "pausedUntil"
    }
}
