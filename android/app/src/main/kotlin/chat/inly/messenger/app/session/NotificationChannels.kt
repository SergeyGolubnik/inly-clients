/*
 * NotificationChannels.kt
 * Inly Android · App · Сессия
 *
 * Что делает: создаёт каналы уведомлений приложения: идущий разговор и перевод, советы и новости (пуши сервера),
 * звонки и сообщения.
 * Зачем: без канала Android не показывает уведомление; важность канала сессии «низкая» — уведомление сервиса не
 * должно звучать и вибрировать посреди разговора; советы и новости — обычной важности (маркетинг и так не чаще раза в
 * день, днём). Имена каналов видны пользователю в настройках, поэтому они из строк; канал советов можно выключить там
 * отдельно — сервис пушей это видит (Фаза 6).
 * Связи: вызывают InlyApplication при запуске, LiveSessionService, MessagePushHandler и ActionNotification перед
 * показом; идентификаторы читают LiveSessionNotification и MessagePushHandler (канал сообщений — NotificationIds в
 * :core).
 */

package chat.inly.messenger.app.session

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import chat.inly.messenger.app.messages.SosSiren
import chat.inly.messenger.core.R
import chat.inly.messenger.core.constants.NotificationIds

/** Каналы уведомлений приложения. */
object NotificationChannels {
    /** Идентификатор канала идущего разговора и перевода; после выхода приложения не менять. */
    const val SESSION = "session"

    /** Создаёт каналы; повторный вызов только обновляет имя — например, после смены языка. */
    fun ensure(context: Context) {
        // Канал идущей сессии: без звука и вибрации.
        val session = NotificationChannel(
            SESSION,
            context.getString(R.string.notification_session_channel),
            NotificationManager.IMPORTANCE_LOW,
        )
        session.setShowBadge(false)
        // Канал советов и новостей Inly: пуши сервера, обычная важность.
        val news = NotificationChannel(
            NotificationIds.NEWS_CHANNEL,
            context.getString(R.string.settings_notifications_tips),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        // Канал звонков: высокая важность и мелодия вызова — входящий должен быть слышен и виден на экране блокировки.
        val calls = NotificationChannel(
            NotificationIds.CALLS_CHANNEL,
            context.getString(R.string.call_channel_nameAndroid),
            NotificationManager.IMPORTANCE_HIGH,
        )
        calls.description = context.getString(R.string.call_channel_descriptionAndroid)
        calls.setSound(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        calls.enableVibration(true)
        // Канал сообщений (блок H): обычная важность, имя — «Чаты».
        val messages = NotificationChannel(
            NotificationIds.MESSAGES_CHANNEL,
            context.getString(R.string.chat_list_title),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        // Канал напоминаний календаря (C-0115): человек сам их включил, поэтому обычная важность.
        val calendar = NotificationChannel(
            NotificationIds.CALENDAR_CHANNEL,
            context.getString(R.string.chat_calendar_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(listOf(session, news, calls, messages, calendar, sos(context)))
        // Прежний канал со звуком: звук канала после создания не меняется, поэтому номер новый.
        manager.deleteNotificationChannel(NotificationIds.SOS_CHANNEL_OLD)
    }

    /**
     * Канал SOS близких (C-0117, ADR-108, ADR-110): баннер и вибрация. Звук с громкостью будильника ведёт [SosSiren]
     * сам: One UI при вибрации не играет звук канала даже с USAGE_ALARM (ERR-0381).
     */
    private fun sos(context: Context): NotificationChannel {
        // Важность наивысшая: баннер поверх других приложений.
        val channel = NotificationChannel(
            NotificationIds.SOS_CHANNEL,
            context.getString(R.string.sos_channel),
            NotificationManager.IMPORTANCE_HIGH,
        )
        // Без звука: сигнал играет SosSiren, иначе на части телефонов он звучал бы дважды.
        channel.setSound(null, null)
        channel.vibrationPattern = SOS_VIBRATION
        channel.enableVibration(true)
        channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        return channel
    }

    /** Длинный толчок и пауза, мс. */
    private const val BUZZ = 800L

    /** Пауза между толчками, мс. */
    private const val REST = 300L

    /** Три длинных толчка: пауза и вибрация по очереди. */
    private val SOS_VIBRATION = longArrayOf(0, BUZZ, REST, BUZZ, REST, BUZZ)
}
