/*
 * GroupModels.kt
 * Inly Android · Models · Группы
 *
 * Что делает: группа, участник и роль (C-0051, ADR-071, protocol/groups.md); ключ чата группы в истории —
 * `g:<group_id>`.
 * Зачем: история, лента и экраны различают чат группы и личный чат по ключу, не заводя второй вид истории.
 * Связи: заполняет GroupDirectory из `GET /v1/groups*`; аналог на iOS — GroupModels.swift.
 */

package chat.inly.messenger.models.groups

/**
 * Роль участника.
 *
 * @property wire значение в протоколе.
 */
public enum class GroupRole(public val wire: String) {
    /** Владелец: роли, передача владения, удаление группы. */
    OWNER("owner"),

    /** Админ: состав, название, фото, ссылка, удаление чужих сообщений, жалобы. */
    ADMIN("admin"),

    /** Участник: пишет и выходит. */
    MEMBER("member"),

    /** Подписчик канала (C-0073, ADR-080): читает, реакции, комментарии (если включены), выходит. */
    SUBSCRIBER("subscriber"),
    ;

    /** Может управлять составом и содержимым (owner или admin); в канале — пишет посты («автор»). */
    public val canManage: Boolean get() = this == OWNER || this == ADMIN

    /** Значения роли. */
    public companion object {
        /** Роль по строке сервера; неизвестная — участник. */
        public fun fromWire(value: String?): GroupRole = entries.firstOrNull { it.wire == value } ?: MEMBER
    }
}

/**
 * Группа.
 *
 * @property id id группы.
 * @property title название.
 * @property photoVersion версия фото; `null` — фото нет.
 * @property myRole моя роль.
 * @property myMemberId мой `member_id`.
 * @property joinApproval вступление по ссылке — с одобрением.
 * @property muted мой «без звука».
 * @property memberCount участников.
 * @property createdAt создана, секунды Unix.
 * @property inviteUrl активная ссылка группы (только owner/admin); `null` — нет.
 * @property disappearS таймер исчезающих сообщений (`disappear_s`, C-0068), секунды; `0` — выключен.
 * @property disappearBy `member_id` того, кто таймер менял последним; `null` — никто.
 * @property kind вид: группа или канал (C-0073, ADR-080).
 * @property comments канал: комментарии включены.
 * @property subscriberCount канал: подписчиков.
 * @property channelEp канал: текущая эпоха ключа (с 1); у группы `0`.
 * @property channelRekey канал: нужна новая эпоха ключа (видят только авторы).
 */
public data class Group(
    val id: String,
    val title: String,
    val photoVersion: Int?,
    val myRole: GroupRole,
    val myMemberId: String,
    val joinApproval: Boolean,
    val muted: Boolean,
    val memberCount: Int,
    val createdAt: Long,
    val inviteUrl: String? = null,
    val disappearS: Int = 0,
    val disappearBy: String? = null,
    val kind: GroupKind = GroupKind.GROUP,
    val comments: Boolean = false,
    val subscriberCount: Int = 0,
    val channelEp: Int = 0,
    val channelRekey: Boolean = false,
) {
    /** Ключ чата группы в истории. */
    public val chatKey: String get() = GroupChat.key(id)

    /** Это канал (C-0073). */
    public val isChannel: Boolean get() = kind == GroupKind.CHANNEL
}

/**
 * Вид группы (`kind`, C-0073): обычная группа или канал.
 *
 * @property wire значение в протоколе.
 */
public enum class GroupKind(public val wire: String) {
    /** Группа: пишут все участники. */
    GROUP("group"),

    /** Канал: пишут владелец и админы, подписчики читают. */
    CHANNEL("channel"),
    ;

    /** Значения вида. */
    public companion object {
        /** Вид по строке сервера; нет поля или неизвестный — группа. */
        public fun fromWire(value: String?): GroupKind = entries.firstOrNull { it.wire == value } ?: GROUP
    }
}

/**
 * Участник группы.
 *
 * @property memberId `member_id` (стабилен и после выхода).
 * @property role роль.
 * @property contactId моя строка контакта, если участник — мой контакт.
 * @property me это я.
 * @property avatarVersion версия фото; `null` — нет.
 * @property devices номера устройств с ключами (адреса конвертов).
 * @property joinedAt когда вступил, секунды Unix; 0 — неизвестно. По нему календарь предлагает отправить события.
 */
public data class GroupMember(
    val memberId: String,
    val role: GroupRole,
    val contactId: String?,
    val me: Boolean,
    val avatarVersion: Int?,
    val devices: List<Int>,
    val joinedAt: Long = 0,
)

/** Ключ чата группы в истории и ленте. */
public object GroupChat {
    /** Префикс ключа. */
    private const val PREFIX = "g:"

    /** Ключ чата группы [groupId]. */
    public fun key(groupId: String): String = PREFIX + groupId.lowercase()

    /** id группы по ключу чата; личный чат — `null`. */
    public fun groupId(chatKey: String?): String? = chatKey?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)

    /** Ключ — чат группы. */
    public fun isGroup(chatKey: String?): Boolean = groupId(chatKey) != null
}
