/*
 * GroupCallModels.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: звонок группы глазами клиента, вход в комнату, ключ кадров участника (C-0071, ADR-078).
 * Зачем: общий язык менеджера звонка, кадров канала, пушей и экранов.
 * Связи: GroupCallManager, GroupCallKeyRing, DeviceChannelEvent.GroupCall.
 */

package chat.inly.messenger.services.groupcall

/**
 * Групповой звонок.
 *
 * @property id id звонка (он же имя комнаты LiveKit).
 * @property groupId группа.
 * @property video начат как видеозвонок.
 * @property startedBy member_id начавшего.
 * @property startedAt начало, секунды Unix.
 * @property ended звонок закончился.
 * @property participants member_id тех, кто сейчас в комнате.
 * @property maxParticipants предел комнаты.
 * @property identities полные identity телефонов в том же порядке, что и participants.
 */
public data class GroupCallInfo(
    val id: String,
    val groupId: String,
    val video: Boolean,
    val startedBy: String,
    val startedAt: Long,
    val ended: Boolean,
    val participants: List<String>,
    val maxParticipants: Int = MAX,
    val identities: List<String> = emptyList(),
) {
    /** Значения звонка. */
    public companion object {
        /** Предел комнаты по умолчанию (`GROUP_CALL_MAX`). */
        public const val MAX: Int = 6
    }
}

/**
 * Вход в комнату LiveKit.
 *
 * @property call звонок.
 * @property url адрес LiveKit (`wss://…/lk`).
 * @property token токен комнаты.
 * @property identity моя identity `<member_id>:<номер подключения телефона>`.
 * @property iceServers наш TURN.
 */
public data class GroupCallJoin(
    val call: GroupCallInfo,
    val url: String,
    val token: String,
    val identity: String,
    val iceServers: List<Ice>,
) {
    /**
     * ICE-сервер.
     *
     * @property urls адреса.
     * @property username имя TURN.
     * @property credential пароль TURN.
     */
    public data class Ice(val urls: List<String>, val username: String?, val credential: String?)
}

/**
 * Ключ кадров участника из `svc: "call_key"` (protocol/group-calls.md § E2EE кадров).
 *
 * @property groupId группа.
 * @property callId звонок.
 * @property fromMember member_id отправителя конверта (сверено с началом [identity]).
 * @property identity identity участника, чей это ключ.
 * @property key 32 байта.
 * @property index номер в кольце ключей 0…15.
 */
public data class GroupCallKey(
    val groupId: String,
    val callId: String,
    val fromMember: String,
    val identity: String,
    val key: ByteArray,
    val index: Int,
) {
    override fun equals(other: Any?): Boolean =
        other is GroupCallKey && other.callId == callId && other.identity == identity && other.index == index &&
            other.key.contentEquals(key)

    override fun hashCode(): Int = (callId.hashCode() * 31 + identity.hashCode()) * 31 + index
}

/** member_id из identity `<member_id>:<номер подключения телефона>`. */
public fun memberOf(identity: String): String = identity.substringBefore(':').lowercase()
