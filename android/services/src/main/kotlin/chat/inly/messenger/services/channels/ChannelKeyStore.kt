/*
 * ChannelKeyStore.kt
 * Inly Android · Services · Каналы
 *
 * Что делает: ключи эпох каналов этого устройства (protocol/channels.md § «Ключ канала»): группа → эпоха → 32 байта;
 * хранятся в SecureStore (как сеансы libsignal), список каналов с ключами — отдельной записью для пакета истории.
 * Зачем: новичок видит всю историю — нужны все эпохи; ключ, раз принятый, не заменяется другим (первый побеждает).
 * Связи: ChannelKeyChannel (приём `channel_key`), ChannelService (шифр постов, раздача), пакет истории
 * (`channel_keys`).
 */

package chat.inly.messenger.services.channels

import chat.inly.messenger.services.storage.SecureStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.Base64

/** Ключи эпох каналов поверх [secure]. */
internal class ChannelKeyStore(private val secure: SecureStore) {
    private val lock = Any()
    private val version = MutableStateFlow(0)

    /** Растёт при каждом новом ключе: посты, ждавшие ключ, перечитываются. */
    val changes: StateFlow<Int> = version.asStateFlow()

    /** Все ключи канала [groupId]: эпоха → ключ. */
    fun keys(groupId: String): Map<Int, ByteArray> = synchronized(lock) { read(groupId) }

    /** Ключ эпохи [ep] канала [groupId] или `null`. */
    fun key(groupId: String, ep: Int): ByteArray? = keys(groupId)[ep]

    /** Есть ли ключ эпохи [ep]. */
    fun has(groupId: String, ep: Int): Boolean = key(groupId, ep) != null

    /** Каналы, для которых есть ключи. */
    fun groups(): Set<String> = synchronized(lock) { index() }

    /**
     * Добавляет ключи [keys] канала [groupId]; уже известную эпоху не меняет, негодные (не 32 байта, эпоха < 1)
     * пропускает. `true` — появилось новое.
     */
    fun put(groupId: String, keys: Map<Int, ByteArray>): Boolean {
        val id = groupId.lowercase()
        val added = synchronized(lock) {
            val known = read(id)
            val fresh = keys.filter { (ep, k) -> ep >= 1 && k.size == ChannelCipher.KEY_BYTES && ep !in known }
            if (fresh.isEmpty()) return@synchronized false
            write(id, known + fresh)
            val index = index()
            if (id !in index) secure.set(INDEX, (index + id).joinToString(","))
            true
        }
        if (added) version.value += 1
        return added
    }

    /** Все ключи всех каналов: группа → эпоха → base64 (кадр `channel_keys` пакета истории). */
    fun export(): Map<String, Map<Int, String>> = synchronized(lock) {
        index().associateWith { id -> read(id).mapValues { B64.encodeToString(it.value) } }
            .filterValues { it.isNotEmpty() }
    }

    /** Ключи из пакета истории: группа → эпоха → base64; кривые пропускаются. */
    fun import(keys: Map<String, Map<Int, String>>) {
        for ((groupId, epochs) in keys) {
            val decoded = epochs.mapNotNull { (ep, k) ->
                runCatching { Base64.getDecoder().decode(k) }.getOrNull()?.let { ep to it }
            }.toMap()
            put(groupId, decoded)
        }
    }

    private fun read(groupId: String): Map<Int, ByteArray> {
        val text = secure.get(PREFIX + groupId.lowercase()) ?: return emptyMap()
        val raw = runCatching { JSON.decodeFromString(SERIALIZER, text) }.getOrNull() ?: return emptyMap()
        return raw.mapNotNull { (ep, k) ->
            val e = ep.toIntOrNull() ?: return@mapNotNull null
            val bytes = runCatching { Base64.getDecoder().decode(k) }.getOrNull() ?: return@mapNotNull null
            e to bytes
        }.toMap()
    }

    private fun write(groupId: String, keys: Map<Int, ByteArray>) {
        val raw = keys.entries.sortedBy { it.key }.associate { it.key.toString() to B64.encodeToString(it.value) }
        secure.set(PREFIX + groupId, JSON.encodeToString(SERIALIZER, raw))
    }

    private fun index(): Set<String> =
        secure.get(INDEX)?.split(",")?.map(String::trim)?.filter(String::isNotEmpty)?.toSet().orEmpty()

    private companion object {
        const val PREFIX = "channel_keys:"
        const val INDEX = "channel_keys"
        val JSON = Json { ignoreUnknownKeys = true }
        val SERIALIZER = MapSerializer(String.serializer(), String.serializer())
        val B64: Base64.Encoder = Base64.getEncoder()
    }
}
