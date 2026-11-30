/*
 * StubMessageLog.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: хранит ленту сообщений заглушки: записи с номерами `seq`, идемпотентную отправку по `client_id`, правки
 * (текст, удаление, реакция, закреп, квитанции) с новым номером записи, как сервер.
 * Зачем: `stubBackend` показывает переписку на эмуляторе без боевого сервера (блок H паритета): лента, квитанции,
 * правки, вложения по частям.
 * Связи: пользуется StubMessagingRoutes и StubPeerReplies; формат записей — backend/dto/MessageDto.
 */

package chat.inly.messenger.services.stub

import chat.inly.messenger.services.backend.dto.FeedItemDto

/** Лента заглушки. */
internal class StubMessageLog {
    /** Записи ленты по порядку появления. */
    private val items = mutableListOf<FeedItemDto>()

    /** Последний выданный номер. */
    private var seq = 0L

    /** Последний номер ленты. */
    @Synchronized
    fun lastSeq(): Long = seq

    /** Записи с номером больше [since], не больше [limit]. */
    @Synchronized
    fun since(since: Long, limit: Int): List<FeedItemDto> =
        items.filter { it.seq > since }.sortedBy { it.seq }.take(limit)

    /** Своя запись по `client_id`, если уже есть. */
    @Synchronized
    fun byClientId(clientId: String): FeedItemDto? = items.firstOrNull { it.clientId == clientId }

    /** Добавляет запись и даёт ей следующий номер; возвращает её. */
    @Synchronized
    fun add(item: FeedItemDto): FeedItemDto {
        seq += 1
        // Запись с выданным номером.
        val added = item.copy(seq = seq)
        items += added
        return added
    }

    /** Меняет запись [id] функцией [change] и даёт ей новый номер; `null` — записи нет. */
    @Synchronized
    fun update(id: String, change: (FeedItemDto) -> FeedItemDto): FeedItemDto? {
        // Место записи в ленте.
        val index = items.indexOfFirst { it.id == id }
        if (index < 0) return null
        seq += 1
        // Изменённая запись с новым номером.
        val updated = change(items[index]).copy(seq = seq)
        items[index] = updated
        return updated
    }

    /** Запись по id. */
    @Synchronized
    fun find(id: String): FeedItemDto? = items.firstOrNull { it.id == id }
}
