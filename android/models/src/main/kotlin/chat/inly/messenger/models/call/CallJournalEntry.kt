/*
 * CallJournalEntry.kt
 * Inly Android · Models · Звонки
 *
 * Что делает: описывает запись журнала звонков на телефоне: с каким контактом, исходящий или входящий, с переводом ли,
 * когда закончился и сколько шёл разговор.
 * Зачем: звонки с контактом показываются в ленте чата вперемешку с сообщениями («как в WhatsApp», iOS 2.0-B); журнал
 * живёт только на этом телефоне, как и на iOS (ADR-051).
 * Связи: пишет CallJournal; читает чат; аналог на iOS — RecentCall.
 */

package chat.inly.messenger.models.call

/**
 * Запись журнала звонков.
 *
 * @property id идентификатор звонка (на сервере) или локальный, если сервер его не выдал.
 * @property contactId контакт, с которым был звонок.
 * @property outgoing звонил этот телефон.
 * @property endedAt когда закончился, секунды Unix по часам телефона.
 * @property durationSeconds сколько шёл разговор; `null` — на звонок не ответили.
 */
public data class CallJournalEntry(
    val id: String,
    val contactId: String,
    val outgoing: Boolean,
    val endedAt: Long,
    val durationSeconds: Int?,
) {
    /** На звонок ответили. */
    val answered: Boolean
        get() = durationSeconds != null
}
