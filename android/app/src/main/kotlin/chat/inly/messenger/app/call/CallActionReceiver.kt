/*
 * CallActionReceiver.kt
 * Inly Android · App · Звонки
 *
 * Что делает: принимает кнопки уведомлений звонка «Отклонить» и «Завершить» и передаёт их движку звонков.
 * Зачем: эти кнопки не открывают экран: звонок должен кончиться сразу, даже если приложение в фоне.
 * Связи: объявлен в AndroidManifest.xml; интенты строит CallIntents; движок —
 * InlyApplication.container.services.calls.
 */

package chat.inly.messenger.app.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.core.logging.AppLog

/** Кнопки уведомлений звонка. */
class CallActionReceiver : BroadcastReceiver() {
    /** «Отклонить» и «Завершить» — одно движение: положить трубку. */
    override fun onReceive(context: Context, intent: Intent) {
        AppLog.note("уведомление звонка: ${intent.action}")
        val container = (context.applicationContext as InlyApplication).container
        val groupCallId = intent.getStringExtra(GroupCallRinger.EXTRA_CALL_ID)
        when {
            intent.action == GroupCallRinger.ACTION_ANSWER && groupCallId != null ->
                container.groupCallRinger.answer(groupCallId)
            intent.action == GroupCallRinger.ACTION_DECLINE && groupCallId != null ->
                container.groupCallRinger.decline(groupCallId)
            // «Завершить» идущего: групповой звонок, если идёт он (сервис звонка у них общий).
            intent.action == CallIntents.ACTION_HANG_UP && container.groupCallRinger.isLive ->
                container.groupCallRinger.hangUp()
            intent.action == CallIntents.ACTION_DECLINE || intent.action == CallIntents.ACTION_HANG_UP ->
                container.services.calls.hangUp()
        }
    }
}
