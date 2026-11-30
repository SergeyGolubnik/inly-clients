/*
 * LinkedDevicesFailureDisplay.kt
 * Inly Android · Настройки · Связанные устройства · Представление
 *
 * Что делает: превращает отказ сервера в текст: устаревший код QR, предел устройств, нет сети, прочие коды.
 * Зачем: ViewModel отдаёт UiText, строки выбираются здесь (conventions.md §2), а не в модели.
 * Связи: читает LinkedDevicesViewModel; строки — `linked_devices_*` и общие `common_error_*`, `backend_error_*`.
 */

package chat.inly.messenger.features.settings.devices

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode

/** Причина отказа словами. */
internal fun BackendError.linkedDevicesReason(): UiText = when (this) {
    BackendError.Network -> UiText.Res(R.string.common_error_noInternet)
    BackendError.Malformed -> UiText.Res(R.string.backend_error_badResponse)
    is BackendError.Http -> when (code) {
        BackendErrorCode.LINK_CODE_INVALID -> UiText.Res(R.string.linked_devices_errorCodeExpired)
        BackendErrorCode.TOO_MANY_DEVICES -> UiText.Res(R.string.linked_devices_errorTooMany)
        else -> UiText.Res(R.string.backend_error_http, status)
    }
}
