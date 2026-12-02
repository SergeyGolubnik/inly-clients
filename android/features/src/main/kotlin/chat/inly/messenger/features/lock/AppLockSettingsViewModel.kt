/*
 * AppLockSettingsViewModel.kt
 * Inly Android · Блокировка · ViewModel Настроек
 *
 * Что делает: раздел «Блокировка» Настроек: включение кода (новый → повтор), смена (текущий → новый → повтор),
 * выключение (текущий), биометрия и время автоблокировки.
 * Зачем: C-0047, ADR-066 — выключить или сменить код можно только зная текущий.
 * Связи: AppLock (:services); вид — AppLockSettingsSection и PinFlowDialog. Аналог на iOS —
 * AppLockSettingsViewModel.swift.
 */

package chat.inly.messenger.features.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.services.lock.APP_LOCK_PIN_LENGTH
import chat.inly.messenger.services.lock.AppLock
import chat.inly.messenger.services.lock.AppLockSettings
import chat.inly.messenger.services.lock.AppLockTimeout
import chat.inly.messenger.services.lock.PinCheck
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Что делает открытый ввод кода. */
public enum class PinFlowGoal {
    /** Включить: новый → повтор. */
    ENABLE,

    /** Сменить: текущий → новый → повтор. */
    CHANGE,

    /** Выключить: текущий. */
    DISABLE,
}

/** Шаг ввода кода. */
public enum class PinFlowStep {
    /** Текущий код. */
    CURRENT,

    /** Новый код. */
    NEW,

    /** Повтор нового. */
    REPEAT,
}

/**
 * Открытый ввод кода в Настройках.
 *
 * @property goal цель.
 * @property step шаг.
 * @property entered введённые цифры шага.
 * @property firstPin новый код до повтора.
 * @property message сообщение под точками.
 * @property busy идёт проверка или запись.
 */
public data class PinFlowState(
    val goal: PinFlowGoal,
    val step: PinFlowStep,
    val entered: String = "",
    val firstPin: String = "",
    val message: PinMessage? = null,
    val busy: Boolean = false,
)

/**
 * Состояние раздела.
 *
 * @property settings настройки блокировки.
 * @property biometricAvailable на телефоне есть отпечаток или лицо.
 * @property flow открытый ввод кода; `null` — закрыт.
 */
public data class AppLockSettingsUiState(
    val settings: AppLockSettings = AppLockSettings(),
    val biometricAvailable: Boolean = false,
    val flow: PinFlowState? = null,
)

/**
 * ViewModel раздела «Блокировка».
 *
 * @property lock блокировка приложения.
 * @property canUseBiometric есть ли на телефоне отпечаток или лицо (спрашивается при каждом показе).
 */
public class AppLockSettingsViewModel(
    private val lock: AppLock,
    private val canUseBiometric: () -> Boolean,
) : ViewModel() {
    /** Открытый ввод кода. */
    private val flow = MutableStateFlow<PinFlowState?>(null)

    /** Доступна ли биометрия. */
    private val biometric = MutableStateFlow(canUseBiometric())

    /** Состояние раздела. */
    public val uiState: StateFlow<AppLockSettingsUiState> =
        combine(lock.settings, biometric, flow) { settings, available, pin ->
            AppLockSettingsUiState(settings, available, pin)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            AppLockSettingsUiState(lock.settings.value, biometric.value),
        )

    /** Раздел снова на виду: биометрию могли добавить в настройках телефона. */
    public fun onAppear() {
        biometric.value = canUseBiometric()
    }

    /** Выключатель «Код-пароль». */
    public fun onPasscodeChange(enabled: Boolean) {
        flow.value = if (enabled) {
            PinFlowState(PinFlowGoal.ENABLE, PinFlowStep.NEW)
        } else {
            PinFlowState(PinFlowGoal.DISABLE, PinFlowStep.CURRENT)
        }
    }

    /** «Сменить код-пароль». */
    public fun onChangePasscode() {
        flow.value = PinFlowState(PinFlowGoal.CHANGE, PinFlowStep.CURRENT)
    }

    /** Выключатель «Отпечаток или лицо». */
    public fun onBiometricChange(enabled: Boolean) {
        lock.setBiometric(enabled)
    }

    /** Выбор автоблокировки. */
    public fun onTimeoutChange(timeout: AppLockTimeout) {
        lock.setTimeout(timeout)
    }

    /** Ввод закрыт без результата. */
    public fun onFlowCancel() {
        flow.value = null
    }

    /** «Стереть» в открытом вводе. */
    public fun onFlowDelete() {
        flow.update { it?.copy(entered = it.entered.dropLast(1)) }
    }

    /** Цифра в открытом вводе. */
    public fun onFlowDigit(digit: Char) {
        // Открытый ввод.
        val state = flow.value ?: return
        if (state.busy || state.entered.length >= APP_LOCK_PIN_LENGTH) return
        // Цифры шага с новой.
        val entered = state.entered + digit
        flow.value = state.copy(entered = entered, message = null)
        if (entered.length == APP_LOCK_PIN_LENGTH) complete(state.copy(entered = entered))
    }

    /** Шаг [state] введён целиком. */
    private fun complete(state: PinFlowState) {
        when (state.step) {
            PinFlowStep.CURRENT -> checkCurrent(state)
            PinFlowStep.NEW -> {
                flow.value = state.copy(step = PinFlowStep.REPEAT, entered = "", firstPin = state.entered)
            }
            PinFlowStep.REPEAT -> if (state.entered == state.firstPin) {
                save(state)
            } else {
                flow.value =
                    state.copy(step = PinFlowStep.NEW, entered = "", firstPin = "", message = PinMessage.Mismatch)
            }
        }
    }

    /** Проверяет текущий код. */
    private fun checkCurrent(state: PinFlowState) {
        flow.value = state.copy(busy = true)
        viewModelScope.launch {
            flow.value = when (val result = lock.check(state.entered)) {
                PinCheck.Ok -> if (state.goal == PinFlowGoal.DISABLE) {
                    lock.disable()
                    null
                } else {
                    state.copy(step = PinFlowStep.NEW, entered = "", busy = false)
                }
                is PinCheck.Wrong ->
                    state.copy(entered = "", busy = false, message = PinMessage.Wrong(result.attemptsLeft))
                is PinCheck.Paused -> state.copy(
                    entered = "",
                    busy = false,
                    message = PinMessage.Paused(secondsUntil(result.untilMillis)),
                )
            }
        }
    }

    /** Записывает новый код. */
    private fun save(state: PinFlowState) {
        flow.value = state.copy(busy = true)
        viewModelScope.launch {
            lock.setPin(state.entered)
            flow.value = null
        }
    }

    /** Секунд до [untilMillis], с округлением вверх. */
    private fun secondsUntil(untilMillis: Long): Long =
        ((untilMillis - System.currentTimeMillis() + MS_IN_SECOND - 1) / MS_IN_SECOND).coerceAtLeast(1)

    /** Постоянные. */
    private companion object {
        /** Сколько держать подписку после ухода экрана, мс. */
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** Миллисекунд в секунде. */
        const val MS_IN_SECOND = 1_000L
    }
}
