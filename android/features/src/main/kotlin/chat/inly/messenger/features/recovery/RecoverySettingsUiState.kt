/*
 * RecoverySettingsUiState.kt
 * Inly Android · Резервная фраза · Состояние раздела Настроек
 *
 * Что делает: описывает раздел «Резервная фраза»: состояние фразы на сервере, отказ, идущее выключение и открытый
 * вопрос перед выключением.
 * Зачем: экран рисует состояние и ничего не решает сам (MVVM, .tech/conventions.md §2); C-0050, ADR-069.
 * Связи: создаёт RecoverySettingsViewModel, рисует RecoverySettingsSection; на iOS — RecoverySettingsViewModel.swift.
 */

package chat.inly.messenger.features.recovery

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.recovery.RecoveryStatus

/**
 * Состояние раздела.
 *
 * @property status состояние фразы на сервере; `null` — ещё не прочитано.
 * @property failure отказ сервера на последнем действии.
 * @property busy идёт выключение фразы.
 * @property confirmsDisable открыт вопрос перед выключением.
 */
@Immutable
public data class RecoverySettingsUiState(
    val status: RecoveryStatus? = null,
    val failure: UiText? = null,
    val busy: Boolean = false,
    val confirmsDisable: Boolean = false,
) {
    /** Фраза создана и работает. */
    public val enabled: Boolean
        get() = status?.enabled == true
}
