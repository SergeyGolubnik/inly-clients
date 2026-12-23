/*
 * CalendarAlerts.kt
 * Inly Android · Десктоп · Напоминания
 *
 * Что делает: пока приложение работает, отдаёт в трей подошедшие напоминания о событиях групп.
 * Зачем: будильников у десктопа нет, а окно может быть скрыто или компьютер мог спать.
 * Связи: ReminderPlanner (общий с Android), Main.kt (трей), CalendarLabels (C-0115).
 */
package chat.inly.desktop

import chat.inly.desktop.ui.CalendarLabels
import chat.inly.desktop.ui.DesktopStrings
import chat.inly.messenger.models.calendar.PlannedReminder
import chat.inly.messenger.services.messages.ReminderPlanner
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * Напоминания десктопа.
 *
 * @property planner общий расчёт.
 */
class CalendarAlerts(private val planner: ReminderPlanner) {
    /** Показано в этом запуске: запись на диск может отстать от следующего расчёта. */
    private val taken = mutableSetOf<String>()

    /** Показывает подошедшее через [show] — заголовок и текст, пока корутину не отменят. */
    suspend fun run(show: (String, String) -> Unit) {
        planner.changes.collectLatest {
            while (true) {
                // Подошедшие и ближайшее.
                val plan = planner.plan()
                planner.take(plan).filter { taken.add(it.mark) }.forEach { show(title(it), text(it)) }
                // Следующий момент; без него ждём изменений.
                val next = plan.nextAt ?: awaitCancellation()
                // После сна таймер отстаёт от часов, поэтому время сверяем не реже раза в минуту.
                delay(((next - Instant.now().epochSecond) * MILLIS).coerceIn(MILLIS, CHECK_MILLIS))
            }
        }
    }

    /** Название события или чей день рождения. */
    private fun title(item: PlannedReminder): String =
        if (item.event.birthday == null) item.event.title else DesktopStrings.calendarBirthdayOf(item.event.title)

    /** Когда и в какой группе. */
    private fun text(item: PlannedReminder): String {
        // Пояс и подпись на момент показа.
        val zone = ZoneId.systemDefault()
        val details = CalendarLabels.details(item.event, zone, LocalDate.now(zone))
        return listOfNotNull(details, planner.groupTitle(item.chatKey)).joinToString(" · ")
    }

    /** Паузы проверки. */
    private companion object {
        /** Миллисекунд в секунде. */
        const val MILLIS = 1_000L

        /** Самая длинная пауза. */
        const val CHECK_MILLIS = 60_000L
    }
}
