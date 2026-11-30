/*
 * InstallReferrerInvite.kt
 * Inly Android · Services · Общение
 *
 * Что делает: один раз после установки читает Install Referrer Google Play и достаёт код приглашения `invite=<КОД>`.
 * Зачем: человек без Inly открыл `https://inly.chat/c/<код>`, страница отправила его в Play с этим кодом (C-0044);
 * после установки код идёт в IncomingLinks — тот же экран «Добавить в контакты?», что у ссылки из интента.
 * Связи: создаёт ServicesGraph; пишет IncomingLinks; флаг «уже читали» — в настройках DataStore.
 */

package chat.inly.messenger.services.communication

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerStateListener
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.URLDecoder
import kotlin.coroutines.resume

/** Код приглашения из Install Referrer: читается один раз за установку. */
internal class InstallReferrerInvite(
    private val context: Context,
    private val store: DataStore<Preferences>,
    private val links: IncomingLinks,
) {
    /** Прочитать referrer, если ещё не читали; найденный код — в [links]. */
    suspend fun deliverOnce() {
        if (store.data.first()[CHECKED] == true) return
        val referrer = read() ?: return
        store.edit { it[CHECKED] = true }
        codeOf(referrer)?.let(links::receive)
    }

    /** Строка referrer; `null` — Play недоступен сейчас (попробуем при следующем запуске). */
    private suspend fun read(): String? = suspendCancellableCoroutine { cont ->
        val client = InstallReferrerClient.newBuilder(context).build()
        val finish = { value: String? ->
            runCatching { client.endConnection() }
            if (cont.isActive) cont.resume(value)
        }
        runCatching {
            client.startConnection(object : InstallReferrerStateListener {
                override fun onInstallReferrerSetupFinished(responseCode: Int) {
                    when (responseCode) {
                        InstallReferrerClient.InstallReferrerResponse.OK ->
                            finish(runCatching { client.installReferrer.installReferrer.orEmpty() }.getOrNull())
                        // Не из Play (сайдлоад, эмулятор без Play) — больше не спрашивать.
                        InstallReferrerClient.InstallReferrerResponse.FEATURE_NOT_SUPPORTED -> finish("")
                        else -> finish(null)
                    }
                }

                override fun onInstallReferrerServiceDisconnected() = finish(null)
            })
        }.onFailure { finish(null) }
    }

    internal companion object {
        /** Флаг «referrer уже прочитан». */
        private val CHECKED = booleanPreferencesKey("inly.install_referrer_checked")

        /** Алфавит Крокфорда (как на сервере, invite-code.mjs). */
        private val CODE = Regex("^[0-9A-HJKMNP-TV-Z]{8}$")

        /** Код из строки referrer `invite=ABCD2345&utm_…`; `null` — кода нет или он не похож на код. */
        fun codeOf(referrer: String): String? = referrer.split('&')
            .map { it.split('=', limit = 2) }
            .firstOrNull { it.size == 2 && it[0] == "invite" }
            ?.let { URLDecoder.decode(it[1], "UTF-8").uppercase().replace("-", "") }
            ?.takeIf(CODE::matches)
    }
}
