/*
 * MetaRow.kt
 * Inly Android · Services · Сообщения · Хранилище истории
 *
 * Что делает: описывает строку таблицы `history_meta` — пару «ключ → значение» для служебных пометок истории.
 * Зачем: курсор ленты и флаг переезда из JSON должны лежать в той же транзакции, что и сообщения (ADR-045),
 * поэтому это не файл настроек, а таблица базы истории.
 * Связи: таблица HistoryDatabase, читает и пишет HistoryDao; ключи задаёт RoomHistoryStorage.
 */

package chat.inly.messenger.services.messages.history

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Служебная пометка истории.
 *
 * @property key имя пометки (`cursor`, `json_imported`).
 * @property value значение пометки строкой.
 */
@Entity(tableName = "history_meta")
internal data class MetaRow(
    @PrimaryKey @ColumnInfo(name = "key") val key: String,
    @ColumnInfo(name = "value") val value: String,
)
