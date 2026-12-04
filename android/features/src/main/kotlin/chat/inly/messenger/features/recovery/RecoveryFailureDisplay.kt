/*
 * RecoveryFailureDisplay.kt
 * Inly Android · Резервная фраза · Представление
 *
 * Что делает: превращает отказ сервера в текст: фраза не подходит, слишком много попыток, нет сети, прочие коды.
 * Зачем: ViewModel отдаёт UiText, строки выбираются здесь (conventions.md §2), а не в модели (C-0050).
 * Связи: читают RecoveryCreateFlow и RecoveryRestoreViewModel; строки — `recovery_error_*` и общие
 * `common_error_*`, `backend_error_*`.
 */

package chat.inly.messenger.features.recovery

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode

/** Причина отказа словами. */
internal fun BackendError.recoveryReason(): UiText = when (this) {
    BackendError.Network -> UiText.Res(R.string.common_error_noInternet)
    BackendError.Malformed -> UiText.Res(R.string.backend_error_badResponse)
    is BackendError.Http -> when (code) {
        BackendErrorCode.RECOVERY_INVALID -> UiText.Res(R.string.recovery_error_invalid)
        BackendErrorCode.RATE_LIMITED -> UiText.Res(R.string.recovery_error_rateLimited)
        else -> UiText.Res(R.string.backend_error_http, status)
    }
}
