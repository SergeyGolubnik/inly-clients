/*
 * TimelineMarks.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: отметки экрана на ленте чата — первое непрочитанное при открытии, закреплённое и подсвеченное сообщение.
 * Зачем: лента — чистая функция сообщений и этих отметок; вместе они не раздувают список параметров.
 * Связи: пользуется ChatTimelineBuilder; создаёт ChatViewModel.
 */

package chat.inly.messenger.features.communication.chat.presentation

/**
 * Отметки ленты.
 *
 * @property firstUnreadId первое непрочитанное при открытии чата; `null` — «Новых сообщений» нет.
 * @property pinnedIds закреплённые сообщения (C-0056, несколько).
 * @property highlightedId подсвеченное сообщение (переход из цитаты или закрепа).
 */
internal class TimelineMarks(
    val firstUnreadId: String? = null,
    val pinnedIds: Set<String> = emptySet(),
    val highlightedId: String? = null,
)
