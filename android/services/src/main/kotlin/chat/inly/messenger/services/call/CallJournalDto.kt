/*
 * CallJournalDto.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: JSON-вид записи журнала звонков для DataStore.
 * Зачем: запись на диск не зависит от типа модели; поля короткие, формат можно расширять.
 * Связи: пишет и читает StoredCallJournal.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallJournalEntry
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Запись журнала на диске.
 *
 * @property id идентификатор звонка.
 * @property contactId контакт.
 * @property outgoing звонил этот телефон.
 * @property endedAt конец звонка, секунды Unix.
 * @property durationSeconds длительность разговора; `null` — без ответа.
 */
@Serializable
internal data class CallJournalDto(
    val id: String,
    @SerialName("contact") val contactId: String,
    val outgoing: Boolean,
    @SerialName("ended_at") val endedAt: Long,
    @SerialName("seconds") val durationSeconds: Int? = null,
) {
    /** Запись модели. */
    fun toEntry(): CallJournalEntry = CallJournalEntry(id, contactId, outgoing, endedAt, durationSeconds)

    /** Значения вида. */
    companion object {
        /** Вид записи [entry] для диска. */
        fun of(entry: CallJournalEntry): CallJournalDto = CallJournalDto(
            entry.id,
            entry.contactId,
            entry.outgoing,
            entry.endedAt,
            entry.durationSeconds,
        )
    }
}
