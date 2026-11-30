/*
 * CallPushHandler.kt
 * Inly Android · App · Звонки
 *
 * Что делает: разбирает пуш звонка из данных FCM (`inly_kind = call | call_missed | call_link_opened |
 * call_peer_back`): входящий — сразу уведомление с экраном поверх блокировки и сообщение движку; остальное —
 * уведомление по строке `push_call_*`. Тот же путь проходит «пуш» сервера-заглушки (`--ez stubBackend true`).
 * Зачем: приложение закрыто, FCM поднимает процесс на несколько секунд: уведомление строится синхронно, до того как
 * процесс могут усыпить, а движок получает звонок следом.
 * Связи: вызывает InlyMessagingService и AppContainer (заглушка); движок — CallService; уведомления —
 * CallNotifications; поля — CallIncoming (:models); задание серверу — docs/ios-parity/E-server-task-call-push.md.
 */

package chat.inly.messenger.app.call

import android.content.Context
import chat.inly.messenger.core.R
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.call.CallIncoming
import chat.inly.messenger.services.call.CallService
import chat.inly.messenger.services.communication.CommunicationPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Приём пушей звонка.
 *
 * @property context контекст приложения.
 * @property calls звонки.
 * @property preferences метки контактов: имя в уведомлении.
 * @property scope область приложения на главном диспетчере.
 */
class CallPushHandler(
    private val context: Context,
    private val calls: CallService,
    private val preferences: CommunicationPreferences,
    private val scope: CoroutineScope,
) {
    /** Данные пуша FCM: `true` — это пуш звонка и он обработан. */
    fun onData(data: Map<String, String>): Boolean {
        // Вид пуша звонка с корректным `call_id`; чужие пуши — не наши.
        val kind = CallIncoming.kindOf(data) ?: return false
        if (kind == CallIncoming.KIND_CALL) {
            CallIncoming.fromData(data)?.let(::onIncoming)
        } else {
            showNotice(kind)
        }
        return true
    }

    /** Входящий звонок: уведомление сразу (пока процесс жив), движок — следом. */
    fun onIncoming(incoming: CallIncoming) {
        AppLog.note("пуш звонка: входящий ${incoming.callId.take(ID_PREFIX)}")
        // Идёт другой звонок: движок ответит звонящему «занято», а показывать нечего.
        if (!calls.state.value.phase.isLive) {
            // Имя собеседника для уведомления.
            val name = CallNames.of(
                context = context,
                prefs = preferences.prefs.value,
                contactId = incoming.contactId,
                isTest = incoming.caller == CallIncoming.Caller.SOVA,
            )
            CallNotifications.showIncoming(context, name, incoming.video)
        }
        scope.launch { calls.receiveIncoming(incoming) }
    }

    /** «Пропущенный звонок», «Собеседник открыл ссылку», «снова на связи»: уведомление по строке `push_call_*`. */
    private fun showNotice(kind: String) {
        // Текст уведомления.
        val text = context.getString(
            when (kind) {
                CallIncoming.KIND_LINK_OPENED -> R.string.push_call_linkOpened
                CallIncoming.KIND_PEER_BACK -> R.string.push_call_peerBack
                else -> R.string.push_call_missed
            },
        )
        CallNotifications.showMissed(context, text)
    }

    /** Значения обработчика. */
    private companion object {
        /** Сколько символов id звонка попадает в журнал. */
        const val ID_PREFIX = 8
    }
}
