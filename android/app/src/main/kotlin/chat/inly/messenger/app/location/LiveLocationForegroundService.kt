/*
 * LiveLocationForegroundService.kt
 * Inly Android · App · Геопозиция
 *
 * Что делает: служба переднего плана типа `location`, пока идёт хоть одна трансляция: точки приходят и при выключенном
 * экране, в шторке видно «Ты делишься геопозицией» и есть «Остановить».
 * Зачем: запуск с открытого экрана обходится без ACCESS_BACKGROUND_LOCATION (C-0118, ADR-105).
 * Связи: запускает LiveLocationHost; передачу ведёт LiveLocationService (:services); кнопка — LiveLocationReceiver.
 */

package chat.inly.messenger.app.location

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.IBinder
import android.text.format.DateFormat
import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.app.messages.MessageIntents
import chat.inly.messenger.app.session.NotificationChannels
import chat.inly.messenger.core.R
import chat.inly.messenger.core.constants.NotificationIds
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.designsystem.tokens.InlyIcon
import java.util.Date

/** Служба идущей трансляции. */
class LiveLocationForegroundService : Service() {
    /** Служба не привязывается. */
    override fun onBind(intent: Intent?): IBinder? = null

    /** Поднимает службу; процесс убит — передача продолжится только при открытии приложения. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val until = intent?.getLongExtra(EXTRA_UNTIL, 0) ?: 0
        val notification = notification(this, until, intent?.getStringExtra(EXTRA_CHAT).orEmpty())
        try {
            startForeground(
                NotificationIds.LIVE_LOCATION_NOTIFICATION,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (failure: SecurityException) {
            refuse(failure)
        } catch (failure: IllegalStateException) {
            refuse(failure)
        }
        return START_NOT_STICKY
    }

    private fun refuse(failure: RuntimeException) {
        AppLog.note("служба геопозиции не запущена (${failure.javaClass.simpleName})")
        stopSelf()
    }

    /** Запуск и остановка. */
    companion object {
        private const val EXTRA_UNTIL = "until"
        private const val EXTRA_CHAT = "chat"
        private const val CODE_OPEN = 71
        private const val CODE_STOP = 72
        private const val MILLIS = 1_000L

        /** Показывает службу до [until] (секунды Unix); касание открывает чат [contactId]. */
        fun start(context: Context, until: Long, contactId: String) {
            val intent = Intent(context, LiveLocationForegroundService::class.java)
                .putExtra(EXTRA_UNTIL, until)
                .putExtra(EXTRA_CHAT, contactId)
            try {
                context.startForegroundService(intent)
            } catch (failure: IllegalStateException) {
                AppLog.note("служба геопозиции: приложение не на экране (${failure.javaClass.simpleName})")
            }
        }

        /** Передача закончена. */
        fun stop(context: Context) {
            context.stopService(Intent(context, LiveLocationForegroundService::class.java))
        }

        private fun notification(context: Context, until: Long, contactId: String): Notification {
            NotificationChannels.ensure(context)
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val open = MessageIntents.openChat(context, contactId)
            val stop = Intent(context, LiveLocationReceiver::class.java)
            val time = DateFormat.getTimeFormat(context).format(Date(until * MILLIS))
            return Notification.Builder(context, NotificationChannels.SESSION)
                .setSmallIcon(InlyIcon.LOCATION.resId)
                .setContentTitle(context.getString(R.string.chat_location_notification))
                .setContentText(context.getString(R.string.chat_location_until, time))
                .setCategory(Notification.CATEGORY_LOCATION_SHARING)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(PendingIntent.getActivity(context, CODE_OPEN, open, flags))
                .addAction(
                    Notification.Action.Builder(
                        Icon.createWithResource(context, InlyIcon.CLOSE.resId),
                        context.getString(R.string.chat_location_stop),
                        PendingIntent.getBroadcast(context, CODE_STOP, stop, flags),
                    ).build(),
                )
                .build()
        }
    }
}

/** «Остановить» в шторке: прекращает все трансляции этого телефона. */
class LiveLocationReceiver : BroadcastReceiver() {
    /** Нажатие кнопки. */
    override fun onReceive(context: Context, intent: Intent) {
        (context.applicationContext as InlyApplication).container.services.chat.location?.stopAll()
    }
}
