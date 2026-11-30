/*
 * CallJournalWatcher.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: следит за состоянием звонка и, когда звонок с контактом перестал идти, пишет запись в журнал: исходящий
 * или входящий, с переводом ли, сколько говорили; пропущенный и неотвеченный — без длительности.
 * Зачем: лента чата показывает звонки с контактом; пропущенный входящий не доходит до экрана конца (Idle), поэтому
 * запись пишется по переходу «идёт → не идёт», а не по фазе «конец».
 * Связи: подписывается на LiveCallEngine.state (CallGraph); пишет CallJournal; запись строит [entryOf].
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.core.util.WallClock
import chat.inly.messenger.models.call.CallJournalEntry
import chat.inly.messenger.models.call.CallRole
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Наблюдатель журнала звонков.
 *
 * @property journal журнал, куда пишутся звонки.
 * @property wallClock часы телефона: время конца звонка.
 */
internal class CallJournalWatcher(private val journal: CallJournal, private val wallClock: WallClock) {
    /** Подписка на состояние звонка [state] в области [scope]. */
    fun watch(state: StateFlow<CallState>, scope: CoroutineScope) {
        scope.launch {
            // Предыдущее состояние: запись пишется, когда идущий звонок перестал идти.
            var previous = state.value
            state.collect { current ->
                if (previous.isLive && !current.isLive) {
                    entryOf(current, wallClock.nowEpochSeconds())?.let(journal::record)
                }
                previous = current
            }
        }
    }

    /** Значения наблюдателя. */
    companion object {
        /**
         * Запись журнала по закончившемуся звонку [state] в момент [endedAt] (секунды Unix); `null` — звонок не с
         * контактом (по ссылке, «Сове» или без собеседника).
         */
        fun entryOf(state: CallState, endedAt: Long): CallJournalEntry? {
            // Журнал ведётся только по контактам: ссылки и проверка связи в ленте чата не нужны.
            val contactId = state.peerContactId ?: return null
            if (state.isTest) return null
            return CallJournalEntry(
                id = state.callId ?: "local-${state.serial}-$endedAt",
                contactId = contactId,
                outgoing = state.role == CallRole.CALLER,
                endedAt = endedAt,
                durationSeconds = state.durationSeconds,
            )
        }
    }
}
