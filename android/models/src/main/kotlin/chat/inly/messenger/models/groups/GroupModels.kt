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
    ;

    /** Может управлять составом и содержимым (owner или admin). */
    public val canManage: Boolean get() = this != MEMBER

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
) {
    /** Ключ чата группы в истории. */
    public val chatKey: String get() = GroupChat.key(id)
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
 */
public data class GroupMember(
    val memberId: String,
    val role: GroupRole,
    val contactId: String?,
    val me: Boolean,
    val avatarVersion: Int?,
    val devices: List<Int>,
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
