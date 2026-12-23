/*
 * CalendarReminders.kt
 * Inly Android · App · Календарь
 *
 * Что делает: заводит будильник на ближайшее напоминание и показывает уведомление о событии группы.
 * Зачем: сервер не знает о событиях, поэтому напоминает сам телефон, в том числе при закрытом приложении (ADR-103).
 * Связи: ReminderPlanner, CalendarAlarmReceiver, AppContainer, MessageIntents, NotificationChannels.
 */

package chat.inly.messenger.app.calendar

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import chat.inly.messenger.app.messages.MessageIntents
import chat.inly.messenger.app.session.NotificationChannels
import chat.inly.messenger.core.R
import chat.inly.messenger.core.constants.NotificationIds
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.models.calendar.PlannedReminder
import chat.inly.messenger.services.messages.ReminderPlanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Напоминания календаря на этом телефоне.
 *
 * @property context контекст приложения.
 * @property planner общий расчёт с десктопом.
 * @property scope область приложения.
 */
class CalendarReminders(
    private val context: Context,
    private val planner: ReminderPlanner,
    private val scope: CoroutineScope,
) {
    /** Расчёты приёмника и подписки идут по одному, иначе уведомление придёт дважды. */
    private val lock = Mutex()

    /** Показано в этом процессе: запись на диск может отстать от следующего расчёта. */
    private val taken = mutableSetOf<String>()

    /** Следит за историей, выбором и группами. */
    fun start() {
        scope.launch { planner.changes.collect { refresh() } }
    }

    /** Показывает подошедшее и заводит следующий будильник. */
    suspend fun refresh(): Unit = lock.withLock {
        // Свежий расчёт: повод мог устареть, пока ждали очереди.
        val plan = planner.plan()
        planner.take(plan).filter { taken.add(it.mark) }.forEach(::show)
        arm(plan.nextAt)
    }

    /**
     * Будильник на [at]. Точные будильники требуют отдельного разрешения, поэтому заводим два обычных: окно на 10 минут
     * и пробуждение из сна.
     */
    private fun arm(at: Long?) {
        // Два интента различаются действием, оба неизменяемы.
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val window = intent(ACTION_WINDOW)
        val idle = intent(ACTION_IDLE)
        if (at == null) {
            alarms.cancel(window)
            alarms.cancel(idle)
            return
        }
        alarms.setWindow(AlarmManager.RTC_WAKEUP, at * MILLIS, WINDOW_MS, window)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at * MILLIS, idle)
    }

    /** Интент приёмнику с действием [action]. */
    private fun intent(action: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, CalendarAlarmReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Уведомление о событии. На закрытом экране названия не видно. */
    private fun show(item: PlannedReminder) {
        NotificationChannels.ensure(context)
        // Выключены в системе — показывать нечего.
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        // Событие в состоянии на момент расчёта.
        val event = item.event
        // Касание открывает чат группы.
        val open = PendingIntent.getActivity(
            context,
            REQUEST_OPEN + item.mark.hashCode(),
            MessageIntents.openChat(context, item.chatKey),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val hidden = Notification.Builder(context, NotificationIds.CALENDAR_CHANNEL)
            .setSmallIcon(InlyIcon.CALENDAR.resId)
            .setContentTitle(context.getString(R.string.chat_calendar_private))
            .build()
        val title = event.title.takeIf { event.birthday == null }
            ?: context.getString(R.string.chat_calendar_birthday_of, event.title)
        val notification = Notification.Builder(context, NotificationIds.CALENDAR_CHANNEL)
            .setSmallIcon(InlyIcon.CALENDAR.resId)
            .setContentTitle(title)
            .setContentText(details(item))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(hidden)
            .build()
        manager.notify(event.id, NotificationIds.CALENDAR_NOTIFICATION, notification)
        AppLog.note("напоминание календаря показано")
    }

    /** Дата, время или возраст и название группы. */
    private fun details(item: PlannedReminder): String {
        // Язык приложения и пояс телефона на момент показа.
        val locale = context.resources.configuration.locales[0]
        val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(item.day)
        val extra = item.event.at?.let {
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
                .format(Instant.ofEpochSecond(it).atZone(ZoneId.systemDefault()))
        } ?: item.event.birthday?.age(item.day)?.let { context.getString(R.string.chat_calendar_turns, it) }
        return listOfNotNull(date, extra, planner.groupTitle(item.chatKey)).joinToString(" · ")
    }

    /** Значения будильника. */
    companion object {
        /** Срабатывание обычного окна. */
        const val ACTION_WINDOW: String = "chat.inly.messenger.action.CALENDAR_WINDOW"

        /** Срабатывание во сне телефона. */
        const val ACTION_IDLE: String = "chat.inly.messenger.action.CALENDAR_IDLE"

        /** Миллисекунд в секунде. */
        private const val MILLIS = 1_000L

        /** Окно будильника: 10 минут, минимум системы без точных будильников. */
        private const val WINDOW_MS = 600_000L

        /** Код интента касания (у уведомлений сообщений свои). */
        private const val REQUEST_OPEN = 6
    }
}
