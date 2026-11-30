/*
 * MessagePushHandler.kt
 * Inly Android · App · Сообщения
 *
 * Что делает: разбирает пуш сообщения из данных FCM (`inly_kind = message`, `inly_contact_id`, `inly_message_id`):
 * забирает ленту в фоне, а если приложение не на виду — показывает уведомление «Новое сообщение» без текста
 * (с именем из меток телефона); касание открывает чат с контактом, кнопка «Ответить» отвечает прямо из уведомления.
 * Тот же путь проходит «пуш» сервера-заглушки.
 * Зачем: сообщения лежат на сервере до квитанции, но текст в пуше не передаётся (приватность, как на iOS); телефон
 * забирает его сам и квитирует после записи на диск.
 * Связи: вызывает InlyMessagingService; лента — MessagesSession; имена — CommunicationPreferences; задание серверу —
 * docs/ios-parity/H-server-task-message-push.md.
 */

package chat.inly.messenger.app.messages

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.graphics.drawable.Icon
import chat.inly.messenger.app.push.PushIntents
import chat.inly.messenger.app.session.NotificationChannels
import chat.inly.messenger.core.R
import chat.inly.messenger.core.constants.NotificationIds
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.messages.MessagesSession
import chat.inly.messenger.services.push.PushLink
import chat.inly.messenger.services.push.PushTap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Приём пушей сообщений.
 *
 * @property context контекст приложения.
 * @property messages лента сообщений.
 * @property preferences метки контактов: имя в уведомлении.
 * @property scope область приложения.
 * @property isForeground приложение на виду: уведомление не нужно, чат и список обновляются сами.
 */
class MessagePushHandler(
    private val context: Context,
    private val messages: MessagesSession,
    private val preferences: CommunicationPreferences,
    private val scope: CoroutineScope,
    private val isForeground: () -> Boolean,
) {
    /** Данные пуша FCM: `true` — это пуш сообщения и он обработан. */
    fun onData(data: Map<String, String>): Boolean {
        if (data[KIND] != KIND_MESSAGE) return false
        AppLog.note("пуш сообщения: пришёл")
        scope.launch { messages.sync() }
        if (!isForeground()) show(data[CONTACT].orEmpty())
        return true
    }

    /** Показывает уведомление контакта [contactId] снова: ответ из уведомления не ушёл. */
    fun restore(contactId: String) {
        show(contactId)
    }

    /** Уведомление «Новое сообщение» от контакта [contactId]: у каждого контакта своё, новое заменяет старое. */
    private fun show(contactId: String) {
        NotificationChannels.ensure(context)
        // Служба уведомлений; выключены — показывать нечего.
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        // Код интента у каждого контакта свой: иначе два уведомления делили бы один интент.
        val code = REQUEST_OPEN + contactId.hashCode()
        // Касание открывает чат с контактом; без контакта в пуше — вкладку «Чаты».
        val open = PendingIntent.getActivity(
            context,
            code,
            if (contactId.isEmpty()) {
                PushIntents.open(context, PushTap(sendId = null, campaign = null, link = PushLink.MESSAGES))
            } else {
                MessageIntents.openChat(context, contactId)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Имя из меток телефона или «Контакт Inly».
        val name = preferences.prefs.value.label(contactId) ?: context.getString(R.string.communication_contact_unnamed)
        val builder = Notification.Builder(context, NotificationIds.MESSAGES_CHANNEL)
            .setSmallIcon(InlyIcon.MESSAGE.resId)
            .setContentTitle(name)
            .setContentText(context.getString(R.string.push_message_new))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_MESSAGE)
        if (contactId.isNotEmpty()) builder.addAction(replyAction(contactId, code))
        manager.notify(contactId, NotificationIds.MESSAGE_NOTIFICATION, builder.build())
    }

    /** Действие «Ответить» с полем ввода: ответ уходит приёмнику без открытия приложения. */
    private fun replyAction(contactId: String, code: Int): Notification.Action {
        // Поле ввода в уведомлении.
        val input = RemoteInput.Builder(MessageIntents.KEY_REPLY)
            .setLabel(context.getString(R.string.push_message_replyPlaceholder))
            .build()
        // Приёмник ответа: PendingIntent изменяем, чтобы система положила в него текст.
        val reply = PendingIntent.getBroadcast(
            context,
            code,
            MessageIntents.reply(context, contactId),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Action.Builder(
            Icon.createWithResource(context, InlyIcon.REPLY.resId),
            context.getString(R.string.push_message_reply),
            reply,
        ).addRemoteInput(input).setSemanticAction(Notification.Action.SEMANTIC_ACTION_REPLY).build()
    }

    /** Значения обработчика. */
    private companion object {
        /** Поле вида пуша. */
        const val KIND = "inly_kind"

        /** Значение вида: сообщение. */
        const val KIND_MESSAGE = "message"

        /** Поле контакта. */
        const val CONTACT = "inly_contact_id"

        /** Код интента касания (у других уведомлений свои). */
        const val REQUEST_OPEN = 4
    }
}
