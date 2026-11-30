/*
 * StubAttachmentFiles.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: хранит файлы вложений заглушки: место под загрузку, части по порядку, готовые файлы собеседника, чтение
 * и «сохранил у себя» (стирание).
 * Зачем: вложения по частям и скачивание на эмуляторе без боевого сервера (блок H паритета).
 * Связи: пользуются StubMessagingRoutes и StubPeerReplies; описание вложения — backend/dto/MessageDto.
 */

package chat.inly.messenger.services.stub

import chat.inly.messenger.services.backend.dto.FeedAttachmentDto
import java.util.UUID

/** Файлы вложений заглушки. */
internal class StubAttachmentFiles {
    /** Байты вложений по id. */
    private val files = mutableMapOf<String, ByteArray>()

    /** Описания вложений, ждущих загрузки или уже загруженных, по id. */
    private val slots = mutableMapOf<String, FeedAttachmentDto>()

    /** Новое место под вложение: описание без байт. */
    @Synchronized
    fun openSlot(attachment: FeedAttachmentDto): String {
        // Идентификатор файла.
        val id = UUID.randomUUID().toString()
        slots[id] = attachment.copy(id = id)
        files[id] = ByteArray(0)
        return id
    }

    /** Добавляет часть к файлу [id]; `true` — файл набрал заявленный размер. */
    @Synchronized
    fun append(id: String, bytes: ByteArray): Boolean {
        // Все байты файла вместе с новой частью.
        val total = (files[id] ?: return false) + bytes
        files[id] = total
        return total.size.toLong() >= (slots[id]?.size ?: Long.MAX_VALUE)
    }

    /** Кладёт готовый файл [bytes] с описанием [attachment]: вложение пира; возвращает его описание с новым id. */
    @Synchronized
    fun store(attachment: FeedAttachmentDto, bytes: ByteArray): FeedAttachmentDto {
        // Идентификатор файла.
        val id = UUID.randomUUID().toString()
        // Описание готового файла.
        val stored = attachment.copy(id = id, size = bytes.size.toLong(), available = true)
        slots[id] = stored
        files[id] = bytes
        return stored
    }

    /** Описание вложения [id]. */
    @Synchronized
    fun slot(id: String): FeedAttachmentDto? = slots[id]?.copy(available = files.containsKey(id))

    /** Байты вложения [id]; `null` — стёрто. */
    @Synchronized
    fun file(id: String): ByteArray? = files[id]

    /** Стирает файл [id] («сохранил у себя»). */
    @Synchronized
    fun erase(id: String) {
        files.remove(id)
    }
}
