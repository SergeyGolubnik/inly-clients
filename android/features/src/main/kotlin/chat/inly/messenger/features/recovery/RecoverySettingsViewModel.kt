/*
 * RecoverySettingsViewModel.kt
 * Inly Android · Резервная фраза · ViewModel раздела Настроек
 *
 * Что делает: ведёт раздел «Резервная фраза»: состояние из `status()`, создание новой фразы потоком и выключение
 * с вопросом перед ним.
 * Зачем: C-0050, ADR-069 — показать фразу заново нельзя, только создать новую или выключить.
 * Связи: RecoveryService (:services), RecoveryCreateFlow, RecoverySettingsUiState; показывает
 * RecoverySettingsSection. Аналог на iOS — RecoverySettingsViewModel.swift.
 */

package chat.inly.messenger.features.recovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.recovery.RecoveryService
import chat.inly.messenger.services.recovery.RecoveryStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel раздела «Резервная фраза».
 *
 * @property recovery резервная фраза телефона: состояние, выключение, новые слова.
 */
public class RecoverySettingsViewModel(private val recovery: RecoveryService) : ViewModel() {
    /** Поток создания: раздел показывает его поверх себя, слова живут в нём. */
    public val create: RecoveryCreateFlow = RecoveryCreateFlow(recovery, viewModelScope)

    /** Изменяемое состояние раздела. */
    private val _uiState = MutableStateFlow(RecoverySettingsUiState())

    /** Состояние раздела. */
    public val uiState: StateFlow<RecoverySettingsUiState> = _uiState.asStateFlow()

    /** Раздел снова на виду: перечитать состояние фразы. */
    public fun onAppear() {
        reload()
    }

    /** «Создать фразу» или «Создать новую»: новые 12 слов. */
    public fun onCreate() {
        create.start()
    }

    /** Поток создания закрыт: слова стёрты, состояние фразы перечитано (её могли включить). */
    public fun onCreateClosed() {
        create.dismiss()
        reload()
    }

    /** «Выключить»: сперва вопрос, фраза — ключ от учётной записи. */
    public fun onDisableRequest() {
        _uiState.update { it.copy(confirmsDisable = true) }
    }

    /** Ответ на вопрос о выключении. */
    public fun onDisableAnswered(confirmed: Boolean) {
        _uiState.update { it.copy(confirmsDisable = false) }
        if (!confirmed) return
        _uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            when (val result = recovery.disable()) {
                is BackendResult.Success -> _uiState.update {
                    it.copy(busy = false, status = RecoveryStatus(enabled = false), failure = null)
                }
                is BackendResult.Failure -> _uiState.update {
                    it.copy(busy = false, failure = result.error.recoveryReason())
                }
            }
        }
    }

    /** Перечитывает состояние фразы на сервере. */
    private fun reload() {
        viewModelScope.launch {
            when (val result = recovery.status()) {
                is BackendResult.Success -> _uiState.update { it.copy(status = result.value, failure = null) }
                is BackendResult.Failure -> _uiState.update { it.copy(failure = result.error.recoveryReason()) }
            }
        }
    }
}
