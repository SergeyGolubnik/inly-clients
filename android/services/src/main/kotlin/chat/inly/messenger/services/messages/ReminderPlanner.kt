/*
 * ReminderPlanner.kt
 * Inly Android · Services · Календарь
 *
 * Что делает: собирает историю, группы и выбор на устройстве в расчёт напоминаний.
 * Зачем: будильник Android и таймер десктопа должны одинаково решать, что и когда показать.
 * Связи: ReminderPlan, ChatServices, CalendarReminders в :app, DesktopReminders.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.calendar.PlannedReminder
import chat.inly.messenger.models.calendar.ReminderPlan
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.ZoneId

/**
 * Напоминания этого устройства.
 *
 * @property chat сервисы чатов.
 * @property now текущее время, секунды Unix.
 * @property zone текущий часовой пояс, читается при каждом расчёте.
 */
public class ReminderPlanner(
    private val chat: ChatServices,
    private val now: () -> Long,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    /** Повод пересчитать: история, выбор, отметки или состав групп изменились. */
    public val changes: Flow<Unit> = combine(
        chat.messages.state.map { it.chats }.distinctUntilChanged(),
        chat.preferences.prefs.map { Triple(it.isLoaded, it.reminders, it.shownReminders) }.distinctUntilChanged(),
        (chat.groups?.groups ?: flowOf(emptyList())).map { active() }.distinctUntilChanged(),
    ) { _, _, _ -> }.conflate()

    /** Расчёт на текущий момент. Настройки ждём: пустой выбор до чтения с диска снял бы будильник. */
    public suspend fun plan(): ReminderPlan {
        // История и группы читаются с диска при создании сервисов.
        val prefs = chat.preferences.prefs.first { it.isLoaded }
        return ReminderPlan.of(chat.messages.state.value.chats, prefs.reminders, active(), now(), zone())
    }

    /** Что пора показать. Отметка ставится до показа, чтобы соседний расчёт не показал второй раз. */
    public fun take(plan: ReminderPlan): List<PlannedReminder> {
        // Уже показанное.
        val shown = chat.preferences.prefs.value.shownReminders.toSet()
        val due = plan.due(shown, zone())
        if (due.isNotEmpty()) chat.preferences.markReminded(due.mapTo(mutableSetOf()) { it.mark })
        return due
    }

    /** Название группы для текста напоминания. */
    public fun groupTitle(chatKey: String): String? =
        chat.groups?.groups?.value?.firstOrNull { it.group.chatKey == chatKey }?.group?.title

    /** Обычные группы, где я состою. */
    private fun active(): Set<String> =
        chat.groups?.groups?.value.orEmpty().filter { !it.group.isChannel }.mapTo(mutableSetOf()) { it.group.chatKey }
}
