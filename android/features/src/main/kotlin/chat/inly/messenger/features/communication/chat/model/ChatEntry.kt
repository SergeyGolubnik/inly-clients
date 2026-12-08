/*
 * ChatEntry.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: строка ленты чата — разделитель дня, «Новые сообщения», звонок, сервисная строка таймера исчезающих
 * (C-0068) или сообщение.
 * Зачем: лента «как в WhatsApp»: дни и первое непрочитанное видны сразу; у каждой строки стабильный id для прокрутки
 * к найденному и подсвеченному сообщению.
 * Связи: строит ChatTimelineBuilder; рисует ChatTimeline; аналог на iOS — ChatTimelineEntry.
 */

package chat.inly.messenger.features.communication.chat.model

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText

/** Строка ленты чата. */
@Immutable
public sealed interface ChatEntry {
    /** Стабильный id строки для списка. */
    public val id: String

    /**
     * Разделитель дня.
     *
     * @property id id строки: начало дня.
     * @property title «Сегодня», «Вчера» или дата.
     */
    public data class Day(override val id: String, val title: UiText) : ChatEntry

    /** «Новые сообщения» перед первым непрочитанным при открытии чата. */
    public data object NewMessages : ChatEntry {
        /** Постоянный id. */
        override val id: String = "new-messages"
    }

    /**
     * Сообщение.
     *
     * @property row данные пузыря.
     */
    public data class Message(val row: ChatMessageRow) : ChatEntry {
        /** Id строки — id сообщения с приставкой, чтобы не совпасть с разделителем. */
        override val id: String get() = messageEntryId(row.id)
    }

    /**
     * Сервисная строка «таймер исчезающих сообщений изменён» (C-0068, ADR-075).
     *
     * @property id id строки: сообщение с приставкой `s-`, чтобы не совпасть с пузырём и разделителем.
     * @property text текст строки: кто и на какой срок включил или выключил таймер.
     */
    public data class Service(override val id: String, val text: UiText) : ChatEntry

    /**
     * Звонок с контактом из журнала звонков на телефоне.
     *
     * @property id id строки: звонок с приставкой.
     * @property isMine звонил этот телефон.
     * @property isMissed на звонок не ответили (пропущенный или неотвеченный).
     * @property title «Исходящий звонок» или «Входящий звонок».
     * @property detail «время · длительность» или «время · Без ответа».
     * @property showsTail хвостик пузыря: первое событие подряд с этой стороны.
     */
    public data class Call(
        override val id: String,
        val isMine: Boolean,
        val isMissed: Boolean,
        val title: UiText,
        val detail: UiText,
        val showsTail: Boolean = true,
    ) : ChatEntry

    /** Служебные значения строк. */
    public companion object {
        /** Id строки сообщения [messageId]. */
        public fun messageEntryId(messageId: String): String = "m-$messageId"
    }
}
