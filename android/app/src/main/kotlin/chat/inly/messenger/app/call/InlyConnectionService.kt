/*
 * InlyConnectionService.kt
 * Inly Android · App · Звонки
 *
 * Что делает: служба Telecom для самоуправляемых звонков Inly: по просьбе системы создаёт соединение исходящего или
 * входящего звонка и записывает его в TelecomBridge.
 * Зачем: через Telecom система считает Inly телефонным приложением: процесс не усыпляют во время звонка, кнопки
 * гарнитуры доходят до звонка, входящий сотовый ставит его на удержание.
 * Связи: объявлена в AndroidManifest.xml (`BIND_TELECOM_CONNECTION_SERVICE`); создаёт InlyConnection; вызывает её
 * TelecomCallSystem через `placeCall` и `addNewIncomingCall`.
 */

package chat.inly.messenger.app.call

import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import chat.inly.messenger.core.logging.AppLog

/** Сколько знаков ключа звонка видно в журнале. */
private const val KEY_LOG_CHARS = 8

/** Служба самоуправляемых звонков. */
class InlyConnectionService : ConnectionService() {
    /** Исходящий звонок: соединение «вызываем». */
    override fun onCreateOutgoingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest,
    ): Connection = connectionOf(request, ringing = false)

    /** Входящий звонок: соединение «звонит». */
    override fun onCreateIncomingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest,
    ): Connection = connectionOf(request, ringing = true)

    /** Система не создала исходящее соединение. */
    override fun onCreateOutgoingConnectionFailed(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?,
    ) {
        AppLog.note("системный звонок: исходящее соединение не создано")
    }

    /** Система не создала входящее соединение (идёт другой звонок, «не беспокоить»). */
    override fun onCreateIncomingConnectionFailed(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?,
    ) {
        request?.let { TelecomBridge.pending.remove(callKey(it), TelecomBridge.PendingState.Ringing) }
        AppLog.note("системный звонок: входящее соединение не создано")
    }

    /** Для отказа и для принятого соединения Telecom может вложить данные запроса (ERR-0048). */
    private fun callKey(request: ConnectionRequest): String =
        request.extras?.getString(TelecomCallSystem.EXTRA_KEY)
            ?: request.extras?.getBundle(TelecomManager.EXTRA_INCOMING_CALL_EXTRAS)
                ?.getString(TelecomCallSystem.EXTRA_KEY).orEmpty()

    /** Соединение по просьбе [request]: ключ и имя лежат в её дополнительных полях. */
    private fun connectionOf(request: ConnectionRequest, ringing: Boolean): Connection {
        // Ключ звонка и имя собеседника из полей, которые положил TelecomCallSystem.
        // Входящий: Telecom может отдать наши поля вложенным пакетом EXTRA_INCOMING_CALL_EXTRAS (ERR-0048) —
        // без ключа движок не найдёт соединение, setActive() не дойдёт, система держит «звонит»
        // (нет режима разговора и Bluetooth).
        val extras = request.extras
        val nested = extras?.getBundle(TelecomManager.EXTRA_INCOMING_CALL_EXTRAS)
        val key = callKey(request)
        val extraName = extras?.getString(TelecomCallSystem.EXTRA_NAME)
        val nestedName = nested?.getString(TelecomCallSystem.EXTRA_NAME)
        val name = (extraName ?: nestedName).orEmpty()
        val shownKey = if (key.isEmpty()) "пуст" else key.take(KEY_LOG_CHARS) // журнал
        AppLog.note("системный звонок: соединение ${if (ringing) "входящее" else "исходящее"}, ключ $shownKey")
        // Соединение звонка.
        val connection = InlyConnection(key)
        connection.setup(name, request.address, ringing)
        TelecomBridge.connections[key] = connection
        // Движок мог уже ответить или положить трубку, пока система создавала соединение.
        TelecomBridge.pending[key]?.let(connection::apply)
        return connection
    }
}
