/*
 * TelecomCallSystem.kt
 * Inly Android · App · Звонки
 *
 * Что делает: системный звонок через Telecom (`TelecomManager`, самоуправляемый `PhoneAccount`): сообщает системе об
 * исходящем и входящем, о начале разговора, удержании и конце; события системы идут движку через TelecomBridge.
 * Зачем: ERR-0205 iOS — система узнаёт о конце звонка только после остановки звука (движок так и вызывает); телефон
 * без Telecom (эмулятор, нет разрешения) не ломает звонок: отчёты возвращают `false`, звонок идёт без системы.
 * Связи: реализует CallSystem (:services); регистрирует аккаунт при создании; соединения создаёт
 * InlyConnectionService; создаёт AppContainer.
 */

package chat.inly.messenger.app.call

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import chat.inly.messenger.core.R
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.services.call.CallSystem
import chat.inly.messenger.services.call.CallSystemListener

/**
 * Системный звонок Telecom.
 *
 * @property context контекст приложения.
 */
class TelecomCallSystem(private val context: Context) : CallSystem {
    /** Служба Telecom; `null` — на устройстве её нет. */
    private val telecom: TelecomManager? = context.getSystemService(TelecomManager::class.java)

    /** Аккаунт Inly в Telecom. */
    private val account = PhoneAccountHandle(ComponentName(context, InlyConnectionService::class.java), ACCOUNT_ID)

    /** Аккаунт зарегистрирован: без этого системе о звонках не сообщить. */
    private val registered: Boolean = register()

    /** События системы идут движку через общий мост. */
    override var listener: CallSystemListener?
        get() = TelecomBridge.listener
        set(value) {
            TelecomBridge.listener = value
        }

    /** Исходящий: просьба `placeCall`; соединение создаст система позже. */
    override fun reportOutgoing(key: String, name: String): Boolean {
        if (!registered) return false
        TelecomBridge.pending.remove(key)
        // Поля просьбы к Telecom: аккаунт, адрес и данные звонка.
        val extras = Bundle().apply {
            putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
            putBundle(TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS, details(key, name))
        }
        return try {
            telecom?.placeCall(addressOf(key), extras)
            telecom != null
        } catch (failure: SecurityException) {
            AppLog.note("системный звонок: исходящий не принят (${failure.javaClass.simpleName})")
            false
        }
    }

    /** Входящий: просьба `addNewIncomingCall`. */
    override fun reportIncoming(key: String, name: String, video: Boolean): Boolean {
        if (!registered) return false
        TelecomBridge.pending[key] = TelecomBridge.PendingState.Ringing
        // Поля просьбы к Telecom: аккаунт, адрес и данные звонка.
        val extras = Bundle().apply {
            putParcelable(TelecomManager.EXTRA_INCOMING_CALL_ADDRESS, addressOf(key))
            putBundle(TelecomManager.EXTRA_INCOMING_CALL_EXTRAS, details(key, name))
        }
        return try {
            telecom?.addNewIncomingCall(account, extras)
            telecom != null
        } catch (failure: SecurityException) {
            TelecomBridge.pending.remove(key, TelecomBridge.PendingState.Ringing)
            AppLog.note("системный звонок: входящий не принят (${failure.javaClass.simpleName})")
            false
        }
    }

    /** Включая быстрый ответ до создания InlyConnection и до изменения режима Android. */
    internal fun hasIncoming(key: String): Boolean = TelecomBridge.pending[key] == TelecomBridge.PendingState.Ringing

    /** Фокус держит Telecom: соединение звонка создано и переведено в «идёт». */
    override fun holdsAudioFocus(key: String): Boolean =
        TelecomBridge.connections.containsKey(key) && TelecomBridge.pending[key] == TelecomBridge.PendingState.Active

    /** Разговор начался. */
    override fun reportActive(key: String) {
        TelecomBridge.pending[key] = TelecomBridge.PendingState.Active
        TelecomBridge.connections[key]?.setActive()
    }

    /** Удержание по решению приложения (звук забрала система) или возврат. */
    override fun reportHold(key: String, onHold: Boolean) {
        // Состояние, которое запоминаем для соединения.
        val state = if (onHold) TelecomBridge.PendingState.OnHold else TelecomBridge.PendingState.Active
        TelecomBridge.pending[key] = state
        TelecomBridge.connections[key]?.apply(state)
    }

    /** Конец звонка: соединение закрывается с причиной. */
    override fun reportEnded(key: String, reason: CallEndReason, local: Boolean) {
        // Причина конца для системы.
        val cause = when {
            local -> DisconnectCause.LOCAL
            reason == CallEndReason.ANSWERED_ELSEWHERE -> DisconnectCause.ANSWERED_ELSEWHERE
            reason == CallEndReason.DECLINED -> DisconnectCause.REJECTED
            reason == CallEndReason.RING_TIMEOUT || reason == CallEndReason.CANCELLED -> DisconnectCause.MISSED
            reason == CallEndReason.BUSY -> DisconnectCause.BUSY
            reason == CallEndReason.ERROR || reason == CallEndReason.LOST_CONNECTION -> DisconnectCause.ERROR
            else -> DisconnectCause.REMOTE
        }
        TelecomBridge.pending[key] = TelecomBridge.PendingState.Ended(cause)
        TelecomBridge.connections.remove(key)?.apply(TelecomBridge.PendingState.Ended(cause))
    }

    /**
     * Регистрирует самоуправляемый аккаунт; `false` — Telecom недоступен, звонки идут без системы. Флаг
     * `CAPABILITY_SELF_MANAGED` помечен устаревшим в новых SDK в пользу библиотеки Jetpack; она не нужна, пока
     * платформенный путь работает на minSdk 29.
     */
    @Suppress("DEPRECATION")
    private fun register(): Boolean {
        // Служба уведомлений; без разрешения на уведомления показывать нечего.
        val manager = telecom ?: return false
        // Аккаунт Inly для Telecom.
        val phoneAccount = PhoneAccount.builder(account, context.getString(R.string.app_name))
            .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
            .build()
        return try {
            manager.registerPhoneAccount(phoneAccount)
            true
        } catch (failure: SecurityException) {
            AppLog.note("системный звонок: аккаунт не зарегистрирован (${failure.javaClass.simpleName})")
            false
        }
    }

    /** Поля, которые узнает InlyConnectionService: ключ звонка и имя собеседника. */
    private fun details(key: String, name: String): Bundle = Bundle().apply {
        putString(EXTRA_KEY, key)
        putString(EXTRA_NAME, name)
    }

    /** Адрес звонка в Telecom: схема `inly`, ключ — отдельная часть (телефонных номеров у «Общения» нет). */
    private fun addressOf(key: String): Uri = Uri.fromParts(SCHEME, key, null)

    /** Поля и значения. */
    companion object {
        /** Ключ звонка в дополнительных полях. */
        const val EXTRA_KEY = "inly_call_key"

        /** Имя собеседника в дополнительных полях. */
        const val EXTRA_NAME = "inly_call_name"

        /** Схема адреса звонка в Telecom. */
        private const val SCHEME = "inly"

        /** Идентификатор аккаунта Inly в Telecom. */
        private const val ACCOUNT_ID = "sova-calls"
    }
}
