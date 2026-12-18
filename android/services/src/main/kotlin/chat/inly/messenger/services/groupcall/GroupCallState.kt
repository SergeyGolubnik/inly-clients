/*
 * GroupCallState.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: состояние моего группового звонка для экранов (Ф4) и системного звонка.
 * Зачем: экраны и ConnectionService смотрят на один поток, не на LiveKit напрямую.
 * Связи: GroupCallManager.
 */

package chat.inly.messenger.services.groupcall

/**
 * Мой групповой звонок.
 *
 * @property phase фаза.
 * @property call звонок; `null` — ещё не знаем (подключаемся) или не было.
 * @property identity моя identity в комнате.
 * @property participants другие участники в комнате.
 * @property micOn мой микрофон включён.
 * @property cameraOn моя камера включена.
 * @property speakerOn Android подтвердил громкую связь.
 * @property error код ошибки сервера (`group_call_full`, `group_call_ended`…) или `connect` — LiveKit не подключился.
 */
public data class GroupCallState(
    val phase: Phase = Phase.IDLE,
    val call: GroupCallInfo? = null,
    val identity: String? = null,
    val participants: List<GroupCallParticipant> = emptyList(),
    val micOn: Boolean = false,
    val cameraOn: Boolean = false,
    val error: String? = null,
    val speakerOn: Boolean = false,
) {
    /** Фаза звонка. */
    public enum class Phase {
        /** Звонка не было. */
        IDLE,

        /** Вход: сервер и комната. */
        CONNECTING,

        /** В комнате. */
        LIVE,

        /** Кончился (вышел, закрыт, не подключились). */
        ENDED,
    }

    /** Звонок идёт или подключается. */
    public val busy: Boolean get() = phase == Phase.CONNECTING || phase == Phase.LIVE
}

/**
 * Участник в комнате (кроме меня).
 *
 * @property identity identity `<member_id>:<номер подключения телефона>`.
 * @property memberId участник группы.
 * @property speaking говорит сейчас.
 * @property micOn микрофон включён.
 * @property cameraOn камера включена.
 * @property secured его ключ кадров получен — видео и звук расшифровываются; иначе «подключается…».
 */
public data class GroupCallParticipant(
    val identity: String,
    val memberId: String,
    val speaking: Boolean,
    val micOn: Boolean,
    val cameraOn: Boolean,
    val secured: Boolean,
)
