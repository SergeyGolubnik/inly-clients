/*
 * PushNotification.kt
 * Inly Android · App · Пуши
 *
 * Что делает: показывает пуш сервера уведомлением в канале «Советы и новости»: заголовок и текст на языке устройства
 * (выбирает сервер), касание открывает приложение в месте пуша; новый пуш заменяет прежний.
 * Зачем: сервер шлёт на Android только данные (контракт — GlassesVoice `backend/API.md`), поэтому уведомление строит
 * приложение — одинаково на переднем плане и в фоне. Маркетинг приходит не чаще раза в день, копить его в шторке
 * незачем. Без разрешения на уведомления (Android 13+) ничего не показывается.
 * Связи: InlyMessagingService (вызывает), NotificationChannels (канал), NotificationIds, PushIntents, ServerPush,
 * InlyIcon (значок).
 */

package chat.inly.messenger.app.push

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import chat.inly.messenger.app.session.NotificationChannels
import chat.inly.messenger.core.constants.NotificationIds
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.services.push.ServerPush

/** Уведомление пуша сервера. */
object PushNotification {
    /** Код интента касания (у уведомления сессии — свои коды, 1 и 2). */
    private const val REQUEST_OPEN_PUSH = 3

    /** Показывает [push]; уведомления выключены — только запись в журнале. */
    fun show(context: Context, push: ServerPush) {
        NotificationChannels.ensure(context)
        // Системная служба уведомлений.
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) {
            AppLog.note("пуши: уведомления выключены — пуш не показан")
            return
        }
        // Касание открывает приложение в месте пуша и засчитывает открытие.
        val open = PendingIntent.getActivity(
            context,
            REQUEST_OPEN_PUSH,
            PushIntents.open(context, push.tap),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Уведомление канала «Советы и новости»: длинный текст раскрывается целиком.
        val notification = Notification.Builder(context, NotificationIds.NEWS_CHANNEL)
            .setSmallIcon(InlyIcon.NOTIFICATIONS.resId)
            .setContentTitle(push.title)
            .setContentText(push.body)
            .setStyle(Notification.BigTextStyle().bigText(push.body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_RECOMMENDATION)
            .build()
        manager.notify(NotificationIds.NEWS_NOTIFICATION, notification)
    }
}
