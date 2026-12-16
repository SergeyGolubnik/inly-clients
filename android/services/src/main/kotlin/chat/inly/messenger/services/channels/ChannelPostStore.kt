/*
 * ChannelPostStore.kt
 * Inly Android · Services · Каналы
 *
 * Что делает: посты каналов на устройстве — как пришли с сервера (тело зашифровано), курсор `seq` ленты и
 * «прочитано до num»; файл на канал в папке приложения.
 * Зачем: лента по курсору без повторной загрузки; открытый текст на диск не пишется — расшифровка при показе,
 * и пост, ждавший ключ, открывается сам, когда ключ пришёл.
 * Связи: ChannelService.
 */

package chat.inly.messenger.services.channels

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Файлы постов: по одному на канал. */
internal interface ChannelFiles {
    /** Текст файла канала [groupId] или `null`. */
    fun read(groupId: String): String?

    /** Записывает файл канала [groupId]. */
    fun write(groupId: String, text: String)

    /** Удаляет файл канала [groupId]. */
    fun delete(groupId: String)
}

/** [ChannelFiles] в папке [dir]: запись через временный файл. */
internal class DirChannelFiles(private val dir: File) : ChannelFiles {
    override fun read(groupId: String): String? = file(groupId).takeIf(File::exists)?.readText()

    override fun write(groupId: String, text: String) {
        dir.mkdirs()
        val tmp = File(dir, "$groupId.json.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file(groupId))) {
            file(groupId).writeText(text)
            tmp.delete()
        }
    }

    override fun delete(groupId: String) {
        file(groupId).delete()
    }

    private fun file(groupId: String) = File(dir, "$groupId.json")
}

/**
 * Лента канала на устройстве.
 *
 * @property seq курсор: последний `seq`, полученный с сервера.
 * @property read прочитано до `num`.
 * @property posts посты и комментарии по id (последняя версия).
 */
@Serializable
internal data class ChannelLogDto(
    val seq: Long = 0,
    val read: Long = 0,
    val posts: List<ChannelPostDto> = emptyList(),
)

/** Ленты каналов поверх [files]. */
internal class ChannelPostStore(
    private val files: ChannelFiles?,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val state = MutableStateFlow<Map<String, ChannelLogDto>>(emptyMap())
    private val lock = Mutex()

    /** Загруженные ленты: id канала → лента. */
    val logs: StateFlow<Map<String, ChannelLogDto>> = state.asStateFlow()

    /** Время последнего поста для сортировки чатов. Холодный запуск читает кэш и без сети, расшифровка не нужна. */
    fun lastPostTimes(channelIds: Flow<List<String>>): Flow<Map<String, Long>> =
        combine(channelIds.distinctUntilChanged(), logs) { ids, cached ->
            buildMap {
                for (id in ids) {
                    // Посты упорядочены по num. Комментарии и удалённые посты канал не поднимают.
                    val posts = (cached[id] ?: log(id)).posts
                    val last = posts.lastOrNull { it.parentId == null && it.deletedAt == null && it.body != null }
                    if (last != null) put(id, last.createdAt)
                }
            }
        }.distinctUntilChanged().flowOn(io)

    /** Лента канала [groupId] (с диска при первом обращении). */
    suspend fun log(groupId: String): ChannelLogDto = lock.withLock { loaded(groupId) }

    /** Новые и изменённые посты [posts] в ленту [groupId]; курсор — не меньше [seq]. */
    suspend fun merge(groupId: String, posts: List<ChannelPostDto>, seq: Long) = lock.withLock {
        val log = loaded(groupId)
        val byId = log.posts.associateBy { it.id }.toMutableMap()
        for (p in posts) {
            val known = byId[p.id]
            if (known == null || p.seq >= known.seq) byId[p.id] = p
        }
        val next = log.copy(
            seq = maxOf(log.seq, seq, posts.maxOfOrNull { it.seq } ?: 0),
            posts = byId.values.sortedBy { it.num },
        )
        save(groupId, next)
    }

    /** Прочитано до [num] (только вверх); `true` — сдвинулось. */
    suspend fun markRead(groupId: String, num: Long): Boolean = lock.withLock {
        val log = loaded(groupId)
        if (num <= log.read) return@withLock false
        save(groupId, log.copy(read = num))
        true
    }

    /** Канала больше нет у меня — лента стирается. */
    suspend fun forget(groupId: String) = lock.withLock {
        state.update { it - groupId }
        withContext(io) { files?.delete(groupId) }
    }

    private suspend fun loaded(groupId: String): ChannelLogDto {
        state.value[groupId]?.let { return it }
        val text = withContext(io) { runCatching { files?.read(groupId) }.getOrNull() }
        val log = text?.let { runCatching { JSON.decodeFromString(ChannelLogDto.serializer(), it) }.getOrNull() }
            ?: ChannelLogDto()
        state.update { it + (groupId to log) }
        return log
    }

    private suspend fun save(groupId: String, log: ChannelLogDto) {
        state.update { it + (groupId to log) }
        val text = JSON.encodeToString(ChannelLogDto.serializer(), log)
        withContext(io) { runCatching { files?.write(groupId, text) } }
    }

    private companion object {
        val JSON = Json { ignoreUnknownKeys = true }
    }
}
