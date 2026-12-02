/*
 * BiometricGate.kt
 * Inly Android · App · Блокировка
 *
 * Что делает: говорит, есть ли на телефоне отпечаток или лицо, и показывает системный запрос BiometricPrompt.
 * Зачем: C-0047, ADR-066 — биометрия лишь быстрый путь к заданному коду; BiometricPrompt требует FragmentActivity,
 * поэтому живёт в модуле приложения, а не в :features.
 * Связи: AppContainer (создаёт), MainActivity (запрос), AppLockSettingsViewModel (доступность).
 */

package chat.inly.messenger.app.lock

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import chat.inly.messenger.core.R
import chat.inly.messenger.core.logging.AppLog

/**
 * Биометрия телефона.
 *
 * @property context контекст приложения.
 */
class BiometricGate(private val context: Context) {
    /** Есть ли настроенный отпечаток или лицо. */
    fun canUse(): Boolean =
        BiometricManager.from(context).canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    /** Показывает системный запрос над [activity]; успех — [onSuccess], отказ и ошибки — молча (остаётся код). */
    fun prompt(activity: FragmentActivity, onSuccess: () -> Unit) {
        if (!canUse()) return
        // Ответ системы приходит на главном потоке.
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                AppLog.note("блокировка: биометрия отменена ($errorCode)")
            }
        }
        // Текст запроса.
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(activity.getString(R.string.lock_biometric_title))
            .setNegativeButtonText(activity.getString(R.string.common_action_cancel))
            .setAllowedAuthenticators(BIOMETRIC_WEAK)
            .build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
    }
}
