/*
 * AppLockViewModel.kt
 * Inly Android · Блокировка · ViewModel
 *
 * Что делает: ввод кода на экране блокировки: копит 4 цифры, проверяет, показывает «неверный код» и отсчёт паузы.
 * Зачем: C-0047, ADR-066 — правила проверки в сервисе, здесь только ввод и отсчёт.
 * Связи: AppLock (:services); экран — AppLockScreen. Аналог на iOS — AppLockViewModel.swift.
 */

package chat.inly.messenger.features.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.services.lock.APP_LOCK_PIN_LENGTH
import chat.inly.messenger.services.lock.AppLock
import chat.inly.messenger.services.lock.PinCheck
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Состояние экрана блокировки.
 *
 * @property entered введённые цифры.
 * @property message сообщение под точками.
 * @property checking идёт проверка кода.
 */
public data class AppLockUiState(
    val entered: String = "",
    val message: PinMessage? = null,
    val checking: Boolean = false,
) {
    /** Клавиатура принимает нажатия. */
    val enabled: Boolean get() = !checking && message !is PinMessage.Paused
}

/**
 * ViewModel экрана блокировки.
 *
 * @property lock блокировка приложения.
 * @property wallClock время на стене, мс (отсчёт паузы).
 */
public class AppLockViewModel(
    private val lock: AppLock,
    private val wallClock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    /** Состояние экрана. */
    private val _uiState = MutableStateFlow(AppLockUiState())

    /** Состояние экрана только для чтения. */
    public val uiState: StateFlow<AppLockUiState> = _uiState.asStateFlow()

    /** Отсчёт паузы. */
    private var countdown: Job? = null

    /** Разблокировка отпечатком или лицом включена. */
    public val biometric: Boolean get() = lock.settings.value.biometric

    init {
        lock.pausedUntil()?.let(::startCountdown)
    }

    /** Нажата цифра. */
    public fun onDigit(digit: Char) {
        // Текущее состояние.
        val state = _uiState.value
        if (!state.enabled || state.entered.length >= APP_LOCK_PIN_LENGTH) return
        // Цифры с новой.
        val entered = state.entered + digit
        _uiState.update { it.copy(entered = entered, message = null) }
        if (entered.length == APP_LOCK_PIN_LENGTH) check(entered)
    }

    /** «Стереть». */
    public fun onDelete() {
        _uiState.update { it.copy(entered = it.entered.dropLast(1)) }
    }

    /** Биометрия подтверждена. */
    public fun onBiometricSuccess() {
        lock.unlockWithBiometric()
    }

    /** Проверяет код [pin]. */
    private fun check(pin: String) {
        _uiState.update { it.copy(checking = true) }
        viewModelScope.launch {
            when (val result = lock.check(pin)) {
                PinCheck.Ok -> _uiState.value = AppLockUiState()
                is PinCheck.Wrong -> _uiState.value = AppLockUiState(message = PinMessage.Wrong(result.attemptsLeft))
                is PinCheck.Paused -> {
                    _uiState.value = AppLockUiState()
                    startCountdown(result.untilMillis)
                }
            }
        }
    }

    /** Показывает «повторите через N с» до [untilMillis]. */
    private fun startCountdown(untilMillis: Long) {
        countdown?.cancel()
        countdown = viewModelScope.launch {
            while (true) {
                // Секунд до конца паузы, с округлением вверх.
                val left = (untilMillis - wallClock() + MS_IN_SECOND - 1) / MS_IN_SECOND
                if (left <= 0) break
                _uiState.update { it.copy(entered = "", message = PinMessage.Paused(left)) }
                delay(MS_IN_SECOND)
            }
            _uiState.update { it.copy(message = null) }
        }
    }

    /** Постоянные. */
    private companion object {
        /** Миллисекунд в секунде. */
        const val MS_IN_SECOND = 1_000L
    }
}
