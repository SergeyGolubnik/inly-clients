/*
 * MemoryHistoryFile.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: хранилище истории в памяти для тестов: снимок в JSON-строке, число записей и признак «история
 * отложена как нечитаемая»; битый текст при загрузке откладывается так же, как это делает боевое хранилище.
 * Зачем: проверять сохранение, чтение и порчу истории без диска и без Room; тесты видят сохранённый снимок строкой,
 * как раньше видели файл.
 * Связи: реализует HistoryStorage; подменяет RoomHistoryStorage в тестах MessagesStore, MessagesRig и сервиса
 * сообщений.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.services.backend.dto.BackendJson
import kotlinx.serialization.SerializationException

/**
 * История в памяти.
 *
 * @property text содержимое «файла»: снимок истории строкой; `null` — истории нет.
 */
internal class MemoryHistoryFile(var text: String? = null) : HistoryStorage {
    /** Сколько раз историю сохраняли. */
    var writes: Int = 0
        private set

    /** История отложена как нечитаемая. */
    var setAside: Boolean = false
        private set

    /** Загрузка: разбирает текст, битый — откладывает и отдаёт пустую историю. */
    override fun load(): MessagesArchive? {
        // Содержимое «файла»; `null` — истории нет.
        val raw = text ?: return null
        return try {
            BackendJson.format.decodeFromString(MessagesArchive.serializer(), raw)
        } catch (_: SerializationException) {
            markAside()
            null
        }
    }

    /** Сохранение: снимок запоминается и пишется строкой. */
    override fun save(archive: MessagesArchive) {
        text = BackendJson.format.encodeToString(MessagesArchive.serializer(), archive)
        writes += 1
    }

    /** Откладывает нечитаемую историю: содержимое пропадает, признак ставится. */
    private fun markAside() {
        text = null
        setAside = true
    }
}
