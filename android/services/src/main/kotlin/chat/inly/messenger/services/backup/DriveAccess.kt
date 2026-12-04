/*
 * DriveAccess.kt
 * Inly Android · Services · Копия переписки
 *
 * Что делает: доступ к скрытой папке приложения на Google Drive (scope `drive.appdata`) через AuthorizationClient
 * Google Play services: токен без окна, если доступ уже дан; иначе — PendingIntent системного окна «выберите аккаунт /
 * разрешите Inly хранить копию»; ответ окна → токен; сброс просроченного токена.
 * Зачем: копия включена по умолчанию (ADR-070 § «Пересмотр»), пользователь только выбирает аккаунт один раз.
 * Связи: AndroidBackup, MainActivity (запуск окна). Только Android — в desktop/shared-excludes.txt.
 */

package chat.inly.messenger.services.backup

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** Итог запроса доступа к Drive. */
public sealed interface DriveGrant {
    /**
     * Доступ есть.
     *
     * @property token токен доступа `drive.appdata`.
     */
    public data class Granted(val token: String) : DriveGrant

    /**
     * Нужно окно Google.
     *
     * @property intent запустить из Activity; ответ — в [AndroidBackup.onConsent].
     */
    public data class NeedsConsent(val intent: PendingIntent) : DriveGrant

    /** Google Play services нет или не ответили. */
    public data object Unavailable : DriveGrant
}

/** Доступ к Drive через AuthorizationClient. */
internal class DriveAccess(private val context: Context) {
    private val client get() = Identity.getAuthorizationClient(context)

    /** Токен без окна или окно согласия. */
    suspend fun grant(): DriveGrant = try {
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()
        result(client.authorize(request).await())
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        DriveGrant.Unavailable
    }

    /** Ответ окна согласия; отказ пользователя — `null`. */
    fun fromConsent(data: Intent?): String? =
        runCatching { client.getAuthorizationResultFromIntent(data).accessToken }.getOrNull()

    /** Токен отвергнут сервером (401): сбросить из кэша Google, следующий `grant` выдаст новый. */
    suspend fun clear(token: String) {
        runCatching { client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await() }
    }

    private fun result(result: AuthorizationResult): DriveGrant {
        val token = result.accessToken
        val intent = result.pendingIntent
        return when {
            result.hasResolution() && intent != null -> DriveGrant.NeedsConsent(intent)
            token != null -> DriveGrant.Granted(token)
            else -> DriveGrant.Unavailable
        }
    }

    private companion object {
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}
