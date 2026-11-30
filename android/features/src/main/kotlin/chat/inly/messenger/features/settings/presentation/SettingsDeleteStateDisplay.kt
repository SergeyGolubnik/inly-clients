/*
 * SettingsDeleteStateDisplay.kt
 * Inly Android · Настройки · Представление
 *
 * Что делает: подпись кнопки «Удалить мои данные» по ходу удаления: «Удалить», «Удаляем…», «Данные удалены»,
 * «Не удалось: причина».
 * Зачем: ViewModel отдаёт значения, тексты — здесь (conventions.md §2).
 * Связи: читает SettingsMyDataSection. Аналог на iOS — SettingsDeleteState+Display.swift.
 */

package chat.inly.messenger.features.settings.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.settings.model.SettingsDeleteState
import chat.inly.messenger.services.backend.BackendError

/** Подпись кнопки удаления. */
internal fun SettingsDeleteState.buttonTitle(): UiText = when (this) {
    SettingsDeleteState.Idle -> UiText.Res(R.string.settings_data_delete)
    SettingsDeleteState.Deleting -> UiText.Res(R.string.settings_data_deleting)
    SettingsDeleteState.Done -> UiText.Res(R.string.settings_data_deleted)
    is SettingsDeleteState.Failed -> UiText.Res(R.string.settings_data_deleteFailed, error.reason())
}

/** Можно ли нажать кнопку: не во время удаления и не после него. */
internal val SettingsDeleteState.canDelete: Boolean
    get() = this == SettingsDeleteState.Idle || this is SettingsDeleteState.Failed

/** Причина отказа словами. */
private fun BackendError.reason(): UiText = when (this) {
    BackendError.Network -> UiText.Res(R.string.common_error_noInternet)
    BackendError.Malformed -> UiText.Res(R.string.backend_error_badResponse)
    is BackendError.Http -> UiText.Res(R.string.backend_error_http, status)
}
