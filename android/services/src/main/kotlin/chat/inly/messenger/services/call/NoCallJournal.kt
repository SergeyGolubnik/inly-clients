/*
 * NoCallJournal.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: пустой журнал звонков: ничего не хранит.
 * Зачем: превью и тесты, которым журнал не нужен, не поднимают хранилище.
 * Связи: реализует CallJournal; подставляется по умолчанию в ChatServices.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallJournalEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Журнал без записей. */
public object NoCallJournal : CallJournal {
    /** Всегда пусто. */
    override val entries: StateFlow<List<CallJournalEntry>> = MutableStateFlow(emptyList())

    /** Не хранит. */
    override fun record(entry: CallJournalEntry): Unit = Unit

    /** Не хранит. */
    override fun forget(contactId: String): Unit = Unit
}
