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
 * @property identity моя identity `<member_id>:<номер подключения телефона>`.
 */
internal class GroupCallKeyRing(
    val groupId: String,
    val callId: String,
    val identity: String,
    private val random: (Int) -> ByteArray = ::secureBytes,
) {
    /** Мой текущий ключ. */
    @Volatile
    var mine: GroupCallKey = fresh(0)
        private set

    /** Чужие ключи по identity (последний пришедший на каждый индекс). */
    private val theirs = mutableMapOf<String, MutableMap<Int, GroupCallKey>>()

    /** Полные identity из последней свежей сверки. Сокет может только сузить этот список. */
    private var permitted = emptySet<String>()

    /** Полные identity LiveKit. У старого и нового телефона один member_id. */
    private val media = mutableSetOf<String>()

    /** После замены телефона повторный кадр LiveKit от прежней identity не возвращает её в состав. */
    private val latestNumber = mutableMapOf<String, Int>()

    /** Ответ на запрос, начатый до выхода из LiveKit, не подтверждает новый вход. */
    @Volatile
    var mediaRevision: Long = 0
        private set

    /** Ушедшие пока ещё могут быть видны в LiveKit. */
    private val revoked = mutableSetOf<String>()

    /** Именно эти участники могли получить текущий ключ. */
    private var admitted = emptySet<String>()

    /** Пока первая отправка не удалась, следующая смена ключа должна заново проверить адрес вошедшего. */
    private val pendingChecks = mutableSetOf<String>()

    /**
     * Задание на рассылку. Индекс меняется даже если в комнате я остался один.
     *
     * @property key текущий ключ.
     * @property recipients подтверждённые адресаты.
     * @property rotate нужно переключить шифрование до рассылки.
     * @property newcomers кому перед отправкой нужно проверить связку libsignal.
     */
    class Delivery(val key: GroupCallKey, val recipients: Set<String>, val rotate: Boolean, val newcomers: Set<String>)

    /** Ключ участника принят: тот же звонок и не мой. `false` — чужой звонок или мой собственный. */
    @Synchronized
    fun accept(key: GroupCallKey): Boolean {
        if (key.callId != callId || key.identity == identity) return false
        if (!current(key.identity) || key.identity in revoked) return false
        theirs.getOrPut(key.identity) { mutableMapOf() }[key.index] = key
        return true
    }

    /** Все известные ключи участников (применить к новой комнате). */
    @Synchronized
    fun known(): List<GroupCallKey> = theirs.values.flatMap { it.values }

    /** Есть ли ключ у участника [identity]. */
    @Synchronized
    fun has(identity: String): Boolean = theirs[identity]?.isNotEmpty() == true

    /** Свежий calls/active. Запрос до события выхода не подтверждает следующий вход. */
    @Synchronized
    fun roster(identities: List<String>, refreshedAt: Long = mediaRevision): Delivery? {
        if (refreshedAt != mediaRevision) return null
        permitted = identities.toSet() - identity
        revoked.removeAll(permitted)
        return update()
    }

    /** Поздний кадр сокета не открывает допуск и не продлевает срок его действия. */
    @Synchronized
    fun restrict(identities: List<String>): Delivery? {
        // Инвалидируем и ещё не завершённый запрос, даже если его получатель пока не известен.
        mediaRevision++
        permitted = permitted.intersect(identities.toSet())
        return update()
    }

    /** Подключились к комнате или увидели новичка через LiveKit. */
    @Synchronized
    fun connected(identities: List<String>): Delivery? {
        // Сравниваем со значениями до снимка, чтобы порядок двух телефонов в нём не влиял на допуск.
        val incoming = identities.filter { memberOf(it) != memberOf(identity) && current(it) }
        media += incoming
        for (who in incoming) latestNumber.merge(memberOf(who), number(who), ::maxOf)
        theirs.keys.removeAll { !current(it) }
        return update()
    }

    /** Номер подключения растёт при смене телефона в этой комнате. */
    private fun number(who: String): Int = who.substringAfter(':').toIntOrNull() ?: 1

    /** Самая новая из известных для этого участника identity или ключ, опередивший вход в комнату. */
    private fun current(who: String): Boolean = number(who) >= (latestNumber[memberOf(who)] ?: 1)

    /** LiveKit зарегистрировал выход. Дубликат после серверного отзыва ключ второй раз не меняет. */
    @Synchronized
    fun disconnected(who: String): Delivery? {
        theirs.remove(who)
        if (!media.remove(who)) return null
        permitted -= who
        revoked.remove(who)
        mediaRevision++
        return update()
    }

    /** Раздача — по member_id только после сверки полной identity в обоих источниках. */
    private fun update(): Delivery? {
        // При двух сессиях одного участника дождаться однозначного адресата.
        val next = media.groupBy(::memberOf).filterValues { phones ->
            phones.size == 1 && phones.single() in permitted && current(phones.single())
        }.keys
        // Сменить материал один раз, даже если вышли несколько участников.
        val removed = admitted - next
        // Остальным участникам повторно отсылать тот же ключ не нужно.
        val added = next - admitted
        admitted = next
        pendingChecks.removeAll(removed)
        pendingChecks.addAll(added)
        return when {
            removed.isNotEmpty() -> {
                revoked += media.filter { memberOf(it) in removed && it !in permitted }
                theirs.keys.removeAll(revoked)
                Delivery(rotate(), next, rotate = true, newcomers = pendingChecks.toSet())
            }
            added.isNotEmpty() -> Delivery(mine, added, rotate = false, newcomers = added)
            else -> null
        }
    }

    /** За время ожидания отправки мог смениться ключ или доступ получателя. */
    @Synchronized
    fun recipients(delivery: Delivery): List<String> =
        if (mine === delivery.key) delivery.recipients.filter { it in admitted } else emptyList()

    /** Поздний результат отправки старого ключа не подтверждает связку после повторного входа. */
    @Synchronized
    fun sent(delivery: Delivery) {
        if (mine === delivery.key) pendingChecks.removeAll(delivery.newcomers)
    }

    /** Новый мой ключ со следующим индексом (кольцо 0…15). */
    @Synchronized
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

        private val RNG = SecureRandom()

        private fun secureBytes(size: Int): ByteArray = ByteArray(size).also(RNG::nextBytes)

        /** Ключ для BaseKeyProvider: строка base64 ровно как в `k` (так же на iOS — один материал на обеих). */
        fun material(key: GroupCallKey): String = java.util.Base64.getEncoder().encodeToString(key.key)
    }
}
