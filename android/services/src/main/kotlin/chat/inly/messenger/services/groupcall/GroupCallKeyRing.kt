/*
 * GroupCallKeyRing.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: мой ключ кадров в звонке и правила рассылки (protocol/group-calls.md § E2EE кадров): при входе —
 * ключ с индексом 0 всем; новичку — текущий; участник ушёл — новый ключ `i + 1 (mod 16)` оставшимся. Чужие ключи,
 * пришедшие раньше, чем я вошёл в комнату, ждут здесь.
 * Зачем: решения о ключах отдельно от LiveKit — их проверяют юнит-тесты.
 * Связи: GroupCallManager (применяет к BaseKeyProvider и шлёт через GroupCallKeyChannel).
 */

package chat.inly.messenger.services.groupcall

import java.security.SecureRandom

/**
 * Ключи одного звонка.
 *
 * @property groupId группа.
 * @property callId звонок.
 * @property identity моя identity `<member_id>:<device_no>`.
 */
internal class GroupCallKeyRing(
    val groupId: String,
    val callId: String,
    val identity: String,
    private val random: (Int) -> ByteArray = ::secureBytes,
) {
    /** Мой текущий ключ. */
    var mine: GroupCallKey = fresh(0)
        private set

    /** Чужие ключи по identity (последний пришедший на каждый индекс). */
    private val theirs = mutableMapOf<String, MutableMap<Int, GroupCallKey>>()

    /** Ключ участника принят: тот же звонок и не мой. `false` — чужой звонок или мой собственный. */
    fun accept(key: GroupCallKey): Boolean {
        if (key.callId != callId || key.identity == identity) return false
        theirs.getOrPut(key.identity) { mutableMapOf() }[key.index] = key
        return true
    }

    /** Все известные ключи участников (применить к новой комнате). */
    fun known(): List<GroupCallKey> = theirs.values.flatMap { it.values }

    /** Есть ли ключ у участника [identity]. */
    fun has(identity: String): Boolean = theirs[identity]?.isNotEmpty() == true

    /** Участник вышел: его ключи больше не нужны. */
    fun forget(identity: String) {
        theirs.remove(identity)
    }

    /** Новый мой ключ со следующим индексом (кольцо 0…15). */
    fun rotate(): GroupCallKey {
        mine = fresh((mine.index + 1) % RING)
        return mine
    }

    private fun fresh(index: Int): GroupCallKey =
        GroupCallKey(groupId, callId, memberOf(identity), identity, random(KEY_BYTES), index)

    companion object {
        /** Размер кольца ключей LiveKit. */
        const val RING = 16

        /** Длина ключа, байт. */
        const val KEY_BYTES = 32

        /** Через сколько после рассылки нового ключа переключать на него шифрование. */
        const val SWITCH_DELAY_MS = 1_000L

        private val RNG = SecureRandom()

        private fun secureBytes(size: Int): ByteArray = ByteArray(size).also(RNG::nextBytes)

        /** Ключ для BaseKeyProvider: строка base64 ровно как в `k` (так же на iOS — один материал на обеих). */
        fun material(key: GroupCallKey): String = java.util.Base64.getEncoder().encodeToString(key.key)
    }
}

/** Кому из участников звонка слать ключ: member_id всех identity, кроме моего member_id. */
internal fun recipientsOf(identities: Collection<String>, me: String): List<String> {
    val mine = memberOf(me)
    return identities.map(::memberOf).filter { it != mine }.distinct()
}
