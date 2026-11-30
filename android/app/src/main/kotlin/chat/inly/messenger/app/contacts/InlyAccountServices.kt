/*
 * InlyAccountServices.kt
 * Inly Android · App · Системные контакты
 *
 * Что делает: аккаунт Inly в системе (аутентификатор без пароля) и синк-адаптер-заглушка.
 * Зачем: записи Inly в Контактах живут под своим аккаунтом, а действия «Написать / Позвонить / Видео в Inly» Контакты
 * берут из contacts.xml синк-адаптера (C-0018, ADR-042). Ничего не синхронизируется, сервер о контактах не знает.
 * Связи: res/xml/authenticator.xml, syncadapter.xml, contacts.xml; PhoneContacts (заводит аккаунт).
 */

package chat.inly.messenger.app.contacts

import android.accounts.AbstractAccountAuthenticator
import android.accounts.Account
import android.accounts.AccountAuthenticatorResponse
import android.app.Service
import android.content.AbstractThreadedSyncAdapter
import android.content.ContentProviderClient
import android.content.Context
import android.content.Intent
import android.content.SyncResult
import android.os.Bundle
import android.os.IBinder

/** Сервис аутентификатора аккаунта Inly. */
class InlyAuthenticatorService : Service() {
    /** Аутентификатор: аккаунт заводит само приложение, вход и токены не нужны. */
    private class Authenticator(context: Context) : AbstractAccountAuthenticator(context) {
        override fun editProperties(response: AccountAuthenticatorResponse?, accountType: String?): Bundle? = null

        override fun addAccount(
            response: AccountAuthenticatorResponse?,
            accountType: String?,
            authTokenType: String?,
            requiredFeatures: Array<out String>?,
            options: Bundle?,
        ): Bundle? = null

        override fun confirmCredentials(
            response: AccountAuthenticatorResponse?,
            account: Account?,
            options: Bundle?,
        ): Bundle? = null

        override fun getAuthToken(
            response: AccountAuthenticatorResponse?,
            account: Account?,
            authTokenType: String?,
            options: Bundle?,
        ): Bundle? = null

        override fun getAuthTokenLabel(authTokenType: String?): String? = null

        override fun updateCredentials(
            response: AccountAuthenticatorResponse?,
            account: Account?,
            authTokenType: String?,
            options: Bundle?,
        ): Bundle? = null

        override fun hasFeatures(
            response: AccountAuthenticatorResponse?,
            account: Account?,
            features: Array<out String>?,
        ): Bundle? = null
    }

    private val authenticator by lazy { Authenticator(this) }

    override fun onBind(intent: Intent?): IBinder? = authenticator.iBinder
}

/** Сервис синк-адаптера-заглушки: нужен только ради contacts.xml. */
class InlySyncService : Service() {
    /** Адаптер, который ничего не делает. */
    private class NoopAdapter(context: Context) : AbstractThreadedSyncAdapter(context, true) {
        override fun onPerformSync(
            account: Account?,
            extras: Bundle?,
            authority: String?,
            provider: ContentProviderClient?,
            syncResult: SyncResult?,
        ) = Unit
    }

    private val adapter by lazy { NoopAdapter(applicationContext) }

    override fun onBind(intent: Intent?): IBinder? = adapter.syncAdapterBinder
}
