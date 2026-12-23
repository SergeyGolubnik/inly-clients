/*
 * CalendarUi.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: состояние открытого календаря группы.
 * Зачем: лист получает готовые события и личный выбор, без доступа к сервисам.
 * Связи: ChatUiState, ChatStateBuilder, ChatCalendarSheet.
 */

package chat.inly.messenger.features.communication.chat

import androidx.compose.runtime.Immutable
import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.calendar.GroupCalendar

/**
 * Открытый календарь.
 *
 * @property calendar события и состояние очереди.
 * @property reminders выбор на этом устройстве по id события.
 * @property canShare есть участник, вступивший после предстоящих событий.
 */
@Immutable
public data class CalendarUi(
    val calendar: GroupCalendar,
    val reminders: Map<String, CalendarReminder> = emptyMap(),
    val canShare: Boolean = false,
)
