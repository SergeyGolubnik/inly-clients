/*
 * CallJournal.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: описывает журнал звонков на телефоне: записи по порядку, добавление и очистка по контакту.
 * Зачем: лента чата показывает звонки с контактом; чат работает с интерфейсом, а хранение скрыто в StoredCallJournal.
 * Связи: пишет CallJournalWatcher; читает ChatViewModel; удаляет чат (ChatsViewModel) через [forget].
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallJournalEntry
import kotlinx.coroutines.flow.StateFlow

/** Журнал звонков на этом телефоне. */
public interface CallJournal {
    /** Записи от старых к новым. */
    public val entries: StateFlow<List<CallJournalEntry>>

    /** Добавляет запись; поздний вход в группу уточняет запись с тем же id без дубля. */
    public fun record(entry: CallJournalEntry)

    /** Убирает звонки контакта [contactId]: чат удалён. */
    public fun forget(contactId: String)

    /** Постоянные значения журнала. */
    public companion object {
        /** Сколько записей хранить: старые вытесняются. */
        public const val LIMIT: Int = 200
    }
}
