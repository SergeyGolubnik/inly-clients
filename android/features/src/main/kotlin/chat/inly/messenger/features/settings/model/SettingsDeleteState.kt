/*
 * SettingsDeleteState.kt
 * Inly Android · Настройки · Модель
 *
 * Что делает: описывает ход «Удалить мои данные»: ничего, удаляется, удалено, не удалось.
 * Зачем: итог показывает сама кнопка раздела «Мои данные», как на iOS.
 * Связи: SettingsUiState; меняет SettingsViewModel; подпись — SettingsDeleteStateDisplay. Аналог на iOS —
 * `SettingsViewModel.DeleteState`.
 */

package chat.inly.messenger.features.settings.model

import chat.inly.messenger.services.backend.BackendError

/** Ход удаления данных. */
public sealed interface SettingsDeleteState {
    /** Ещё не удаляли. */
    public data object Idle : SettingsDeleteState

    /** Удаляется. */
    public data object Deleting : SettingsDeleteState

    /** Удалено. */
    public data object Done : SettingsDeleteState

    /**
     * Не удалось.
     *
     * @property error отказ сервера или сети.
     */
    public data class Failed(val error: BackendError) : SettingsDeleteState
}
