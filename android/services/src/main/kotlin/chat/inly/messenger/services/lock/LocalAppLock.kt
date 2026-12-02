/*
 * LocalAppLock.kt
 * Inly Android · Services · Блокировка
 *
 * Что делает: блокировка приложения на устройстве: хранит хеш кода, проверяет ввод с паузой после 5 неверных
 * попыток (30 с, дальше вдвое до 5 мин), блокирует при холодном старте и после ухода в фон дольше автоблокировки.
 * Зачем: C-0047, ADR-066 — переписка закрыта кодом; правила общие с iOS.
 * Связи: реализует AppLock; хранилище — AppLockStore; хеш — PinHasher; создаёт ServicesGraph.
 */

package chat.inly.messenger.services.lock

import chat.inly.messenger.core.logging.AppLog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.Base64

/**
 * Блокировка приложения кодом-паролем.
 *
 * @property store запись на диске.
 * @property io диспетчер для расчёта хеша.
 * @property wallClock время на стене, мс (пауза ввода переживает перезапуск).
 * @property monotonic монотонное время, мс (автоблокировка не обманывается сменой часов).
 * @property hasher хеш кода.
 */
internal class LocalAppLock(
    private val store: AppLockStore,
    private val io: CoroutineDispatcher,
    private val wallClock: () -> Long,
    private val monotonic: () -> Long,
    private val hasher: PinHasher = PinHasher(),
) : AppLock {
    /** Запись в памяти; источник правды после чтения. */
    private var record: AppLockRecord = store.read()

    /** Настройки. */
    private val _settings = MutableStateFlow(record.settings)
    override val settings: StateFlow<AppLockSettings> = _settings.asStateFlow()

    /** Холодный старт с заданным кодом — сразу заблокировано. */
    private val _locked = MutableStateFlow(record.settings.enabled)
    override val locked: StateFlow<Boolean> = _locked.asStateFlow()

    /** Когда приложение ушло в фон (монотонные мс); `null` — на виду. */
    private var backgroundAt: Long? = null

    override suspend fun setPin(pin: String) {
        require(pin.length == APP_LOCK_PIN_LENGTH && pin.all(Char::isDigit)) { "pin: $APP_LOCK_PIN_LENGTH digits" }
        // Новая соль на каждый код.
        val salt = hasher.newSalt()
        // Хеш считается вне главного потока: 120 000 итераций.
        val hash = withContext(io) { hasher.hash(pin, salt, PinHasher.ITERATIONS) }
        save(
            record.copy(
                settings = record.settings.copy(enabled = true),
                salt = encode(salt),
                hash = encode(hash),
                iterations = PinHasher.ITERATIONS,
                failures = 0,
                pausedUntil = 0,
            ),
        )
        AppLog.note("блокировка: код задан")
    }

    override fun disable() {
        save(AppLockRecord(settings = AppLockSettings(timeout = record.settings.timeout)))
        _locked.value = false
        AppLog.note("блокировка: выключена")
    }

    override fun setBiometric(enabled: Boolean) {
        if (!record.settings.enabled) return
        save(record.copy(settings = record.settings.copy(biometric = enabled)))
    }

    override fun setTimeout(timeout: AppLockTimeout) {
        save(record.copy(settings = record.settings.copy(timeout = timeout)))
    }

    override suspend fun check(pin: String): PinCheck {
        // Пауза ещё идёт.
        val paused = pausedUntil()
        return when {
            paused != null -> PinCheck.Paused(paused)
            !record.settings.enabled -> PinCheck.Ok
            matches(pin) -> {
                save(record.copy(failures = 0, pausedUntil = 0))
                _locked.value = false
                PinCheck.Ok
            }
            else -> wrong()
        }
    }

    /** Совпадает ли код [pin] с сохранённым; хеш считается в фоне. */
    private suspend fun matches(pin: String): Boolean {
        // Снимок записи.
        val current = record
        return withContext(io) {
            hasher.matches(pin, decode(current.salt), current.iterations, decode(current.hash))
        }
    }

    /** Неверный код: счётчик и, с пятой попытки, пауза 30 с, дальше вдвое на каждой, не больше 5 минут. */
    private fun wrong(): PinCheck {
        // Неверных подряд с этой попыткой.
        val failures = record.failures + 1
        if (failures < MAX_ATTEMPTS) {
            save(record.copy(failures = failures))
            return PinCheck.Wrong(MAX_ATTEMPTS - failures)
        }
        // Длина паузы.
        val pause = (FIRST_PAUSE_MS shl (failures - MAX_ATTEMPTS).coerceAtMost(MAX_SHIFT)).coerceAtMost(MAX_PAUSE_MS)
        // Конец паузы.
        val until = wallClock() + pause
        save(record.copy(failures = failures, pausedUntil = until))
        AppLog.note("блокировка: $failures неверных, пауза ${pause / MS_IN_SECOND} с")
        return PinCheck.Paused(until)
    }

    override fun pausedUntil(): Long? = record.pausedUntil.takeIf { it > wallClock() }

    override fun unlockWithBiometric() {
        save(record.copy(failures = 0, pausedUntil = 0))
        _locked.value = false
    }

    override fun movedToBackground() {
        if (!_locked.value) backgroundAt = monotonic()
    }

    override fun movedToForeground() {
        // Время ухода в фон; нет — приложение и не уходило или уже заблокировано.
        val since = backgroundAt ?: return
        backgroundAt = null
        if (record.settings.enabled && monotonic() - since >= record.settings.timeout.seconds * MS_IN_SECOND) {
            _locked.value = true
        }
    }

    /** Пишет запись на диск и обновляет поток настроек. */
    private fun save(value: AppLockRecord) {
        record = value
        store.write(value)
        _settings.value = value.settings
    }

    /** Байты в Base64. */
    private fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    /** Base64 в байты; битая строка — пусто (код не совпадёт). */
    private fun decode(text: String): ByteArray = runCatching { Base64.getDecoder().decode(text) }
        .getOrDefault(ByteArray(0))

    /** Правила блокировки (общие с iOS). */
    companion object {
        /** Неверных попыток до паузы. */
        const val MAX_ATTEMPTS: Int = 5

        /** Первая пауза, мс. */
        private const val FIRST_PAUSE_MS = 30_000L

        /** Самая долгая пауза, мс. */
        private const val MAX_PAUSE_MS = 300_000L

        /** Предел сдвига (защита от переполнения). */
        private const val MAX_SHIFT = 8

        /** Миллисекунд в секунде. */
        private const val MS_IN_SECOND = 1_000L
    }
}
