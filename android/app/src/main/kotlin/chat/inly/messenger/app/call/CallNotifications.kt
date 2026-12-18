/*
 * CallNotifications.kt
 * Inly Android · App · Звонки
 *
 * Что делает: строит и показывает уведомления звонка — входящий (стиль звонка с «Ответить» / «Отклонить», открывает
 * экран поверх экрана блокировки), идущий (с «Завершить»), пропущенный и «Разрешите микрофон».
 * Зачем: звонок при закрытом приложении и заблокированном экране живёт уведомлением с `fullScreenIntent`; без права
 * на полноэкранные уведомления оно показывается обычным heads-up. Текст — только имя собеседника: пуш звонка несёт
 * идентификаторы без имён (имя — из метки на телефоне).
 * Связи: пользуются CallCoordinator, CallForegroundService и InlyMessagingService; каналы — NotificationChannels;
 * номера — NotificationIds; интенты — CallIntents.
 */

package chat.inly.messenger.app.call

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.os.Build
import chat.inly.messenger.app.session.NotificationChannels
import chat.inly.messenger.core.R
import chat.inly.messenger.core.constants.NotificationIds
import chat.inly.messenger.designsystem.tokens.InlyIcon

/** Уведомления звонка. */
object CallNotifications {
    /** Номер PendingIntent «Ответить». */
    private const val CODE_ANSWER = 11

    /** Номер PendingIntent «Отклонить». */
    private const val CODE_DECLINE = 12

    /** Номер PendingIntent «Завершить». */
    private const val CODE_HANG_UP = 13

    /** Номер PendingIntent касания уведомления. */
    internal const val CODE_OPEN = 14

    /** Показывает входящий звонок от [name]: [withVideo] — с камерой. */
    fun showIncoming(context: Context, name: String, withVideo: Boolean) {
        lastIncoming = name to withVideo
        // Окно звонка на экране: свои кнопки и мелодия там, уведомление сверху дублирует их (ERR-0069).
        if (CallActivity.visible) return
        NotificationChannels.ensure(context)
        // Служба уведомлений; без разрешения на уведомления показывать нечего.
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        // Текст уведомления.
        val text = context.getString(if (withVideo) R.string.call_incoming_videoTitle else R.string.call_incoming_plain)
        manager.notify(NotificationIds.CALL_INCOMING_NOTIFICATION, incoming(context, name, text))
    }

    /** Возвращает уведомление входящего, когда окно звонка ушло с экрана, а звонок ещё звонит. */
    fun restoreIncoming(context: Context) {
        val (name, withVideo) = lastIncoming ?: return
        showIncoming(context, name, withVideo)
    }

    /** Имя и вид последнего входящего — для [restoreIncoming]. */
    @Volatile
    private var lastIncoming: Pair<String, Boolean>? = null

    /** Снимает уведомление входящего: ответили, отклонили или звонящий передумал. */
    fun cancelIncoming(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NotificationIds.CALL_INCOMING_NOTIFICATION)
    }

    /** Уведомление идущего звонка для foreground-сервиса. */
    fun ongoing(context: Context, name: String, isGroup: Boolean): Notification {
        NotificationChannels.ensure(context)
        // После Back показываем окно владельца звонка без повторного подключения.
        val open = if (isGroup) {
            GroupCallIntents.openScreen(context, CODE_OPEN)
        } else {
            CallIntents.openScreen(context, code = CODE_OPEN)
        }
        // Построитель уведомления.
        val builder = Notification.Builder(context, NotificationChannels.SESSION)
            .setSmallIcon(InlyIcon.CALL.resId)
            .setContentTitle(name)
            .setContentText(context.getString(R.string.call_notification_ongoingAndroid))
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
        // Кнопка уведомления «Завершить».
        val hangUp = CallIntents.broadcast(context, CallIntents.ACTION_HANG_UP, CODE_HANG_UP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setStyle(Notification.CallStyle.forOngoingCall(person(name), hangUp))
        } else {
            builder.addAction(action(context.getString(R.string.call_control_end), hangUp))
        }
        return builder.build()
    }

    /** Показывает «Пропущенный звонок» с текстом [text] (`push_call_*`). */
    fun showMissed(context: Context, text: String) {
        NotificationChannels.ensure(context)
        // Служба уведомлений; без разрешения на уведомления показывать нечего.
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        // Готовое уведомление.
        val notification = Notification.Builder(context, NotificationIds.CALLS_CHANNEL)
            .setSmallIcon(InlyIcon.CALL.resId)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(text)
            .setCategory(Notification.CATEGORY_MISSED_CALL)
            .setAutoCancel(true)
            .setContentIntent(CallIntents.openScreen(context, code = CODE_OPEN))
            .build()
        manager.notify(NotificationIds.CALL_MISSED_NOTIFICATION, notification)
    }

    /** Показывает «Разрешите микрофон…»: на входящий ответить не удалось без разрешения. */
    fun showMicrophoneDenied(context: Context) {
        NotificationChannels.ensure(context)
        // Служба уведомлений; без разрешения на уведомления показывать нечего.
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        // Готовое уведомление.
        val notification = Notification.Builder(context, NotificationIds.CALLS_CHANNEL)
            .setSmallIcon(InlyIcon.CALL.resId)
            .setContentTitle(context.getString(R.string.call_mic_deniedTitle))
            .setContentText(context.getString(R.string.call_mic_deniedAnswer))
            .setAutoCancel(true)
            .build()
        manager.notify(NotificationIds.CALL_MICROPHONE_NOTIFICATION, notification)
    }

    /** Входящее: стиль звонка на Android 12+, обычные кнопки раньше; `fullScreenIntent` открывает экран звонка. */
    private fun incoming(context: Context, name: String, text: String): Notification {
        // Кнопка уведомления «Ответить».
        val answer = CallIntents.openScreen(context, CallIntents.ACTION_ANSWER, CODE_ANSWER)
        // Кнопка уведомления «Отклонить».
        val decline = CallIntents.broadcast(context, CallIntents.ACTION_DECLINE, CODE_DECLINE)
        // Построитель уведомления.
        val builder = Notification.Builder(context, NotificationIds.CALLS_CHANNEL)
            .setSmallIcon(InlyIcon.CALL.resId)
            .setContentTitle(name)
            .setContentText(text)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setContentIntent(CallIntents.openScreen(context, code = CODE_OPEN))
            .setFullScreenIntent(CallIntents.openScreen(context, code = CODE_OPEN), true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setStyle(Notification.CallStyle.forIncomingCall(person(name), decline, answer))
        } else {
            builder.addAction(action(context.getString(R.string.call_incoming_decline), decline))
            builder.addAction(action(context.getString(R.string.call_incoming_answer), answer))
        }
        return builder.build()
    }

    /** Собеседник для стиля звонка. */
    private fun person(name: String): Person = Person.Builder().setName(name).setImportant(true).build()

    /** Кнопка уведомления без иконки. */
    private fun action(title: String, intent: PendingIntent): Notification.Action =
        Notification.Action.Builder(null, title, intent).build()
}
