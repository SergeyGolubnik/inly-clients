/*
 * MessageReplyReceiver.kt
 * Inly Android · App · Сообщения
 *
 * Что делает: принимает ответ, набранный в уведомлении сообщения (RemoteInput), отправляет его контакту обычным
 * сообщением и убирает уведомление; при отказе возвращает уведомление, а сообщение остаётся «не отправлено» в чате.
 * Зачем: ответ из уведомления без открытия приложения (iOS: действие «Ответить» у уведомления сообщения).
 * Связи: объявлен в AndroidManifest.xml; интент и ключ — MessageIntents; отправка — MessageSender (ServicesGraph.chat);
 * уведомление — MessagePushHandler.
 */

package chat.inly.messenger.app.messages

import android.app.NotificationManager
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.core.constants.NotificationIds
import chat.inly.messenger.core.logging.AppLog
import kotlinx.coroutines.launch

/** Ответ из уведомления сообщения. */
class MessageReplyReceiver : BroadcastReceiver() {
    /** Отправляет набранный текст контакту из интента; процесс живёт до конца отправки (`goAsync`). */
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != MessageIntents.ACTION_REPLY) return
        // Контакт и набранный текст; пустое не отправляется.
        val contactId = intent.getStringExtra(MessageIntents.EXTRA_CONTACT) ?: return
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(MessageIntents.KEY_REPLY)?.toString()
            ?.trim().orEmpty()
        if (text.isEmpty()) return
        AppLog.note("ответ из уведомления: отправка")
        // Контейнер приложения и ожидание завершения работы приёмника.
        val container = (context.applicationContext as InlyApplication).container
        val pending = goAsync()
        container.appScope.launch {
            try {
                // Итог отправки: `null` — принято сервером.
                val failure = container.services.chat.messages.send(text = text, contactId = contactId)
                // Принято — уведомление уходит; отказ — оно остаётся, сообщение «не отправлено» ждёт в чате.
                if (failure == null) {
                    context.getSystemService(NotificationManager::class.java)
                        .cancel(contactId, NotificationIds.MESSAGE_NOTIFICATION)
                } else {
                    AppLog.note("ответ из уведомления: не отправлен")
                    container.messagePush.restore(contactId)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
