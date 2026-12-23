/*
 * CalendarAlarmReceiver.kt
 * Inly Android · App · Календарь
 *
 * Что делает: пересчитывает напоминания по будильнику, после перезагрузки, обновления и смены времени или пояса.
 * Зачем: система стирает будильники при перезагрузке, а утро дня рождения зависит от местного пояса.
 * Связи: CalendarReminders, AndroidManifest.
 */

package chat.inly.messenger.app.calendar

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import chat.inly.messenger.app.InlyApplication
import kotlinx.coroutines.launch

/** Приёмник поводов пересчитать напоминания. */
class CalendarAlarmReceiver : BroadcastReceiver() {
    /** Процесс живёт до конца расчёта (`goAsync`). Содержимое интента не используется. */
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        // Контейнер приложения и ожидание завершения работы приёмника.
        val container = (context.applicationContext as InlyApplication).container
        val pending = goAsync()
        container.appScope.launch {
            try {
                container.calendarReminders.refresh()
            } finally {
                pending.finish()
            }
        }
    }

    /** Допустимые поводы. */
    private companion object {
        /** Свои будильники и системные события из манифеста. */
        val ACTIONS = setOf(
            CalendarReminders.ACTION_WINDOW,
            CalendarReminders.ACTION_IDLE,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
        )
    }
}
