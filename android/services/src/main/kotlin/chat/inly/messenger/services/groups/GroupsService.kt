/*
 * GroupsService.kt
 * Inly Android · Services · Группы
 *
 * Что делает: публичный вход в группы для экранов (C-0051): мои группы с участниками, создание, название, «без звука»,
 * состав, роли, выход, ссылка и заявки, жалобы. Сообщения группы идут обычным MessagesService с ключом чата `g:<id>`.
 * Зачем: экраны не знают о сервере и шифровании; ошибки — короткой причиной [GroupFailure].
 * Связи: реализует GroupDirectory; аналог на iOS — GroupsService.swift.
 */

package chat.inly.messenger.services.groups

import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Группа с участниками.
 *
 * @property group группа.
 * @property members активные участники (я — с `me = true`).
 */
public data class GroupEntry(val group: Group, val members: List<GroupMember>) {
    /** Участник по `member_id`. */
    public fun member(memberId: String?): GroupMember? = members.firstOrNull { it.memberId == memberId }
}

/** Причина отказа. */
public enum class GroupFailure {
    /** Нет связи. */
    NETWORK,

    /** Группы нет или я не участник. */
    NOT_FOUND,

    /** Не хватает роли. */
    FORBIDDEN,

    /** Уже 50 участников. */
    FULL,

    /** Владелец выходит только после передачи владения. */
    OWNER_MUST_TRANSFER,

    /** Ссылка неверна или отозвана. */
    INVITE_INVALID,

    /** Группы выключены на сервере. */
    UNAVAILABLE,

    /** Канал: у меня или у кого-то из добавляемых старая сборка без каналов (C-0073). */
    NEEDS_UPDATE,

    /** Канал: нет ключа текущей эпохи — ждём его от автора. */
    NO_KEY,

    /** Канал: комментарии выключены. */
    COMMENTS_OFF,

    /** Иное. */
    OTHER,
    ;

    /** Разбор ошибки сервера. */
    internal companion object {
        fun from(error: BackendError): GroupFailure = when (error) {
            BackendError.Network -> NETWORK
            BackendError.Malformed -> OTHER
            is BackendError.Http -> when (error.code) {
                BackendErrorCode.GROUP_NOT_FOUND -> NOT_FOUND
                BackendErrorCode.GROUP_FORBIDDEN -> FORBIDDEN
                BackendErrorCode.GROUP_FULL -> FULL
                BackendErrorCode.OWNER_MUST_TRANSFER -> OWNER_MUST_TRANSFER
                BackendErrorCode.GROUP_INVITE_INVALID -> INVITE_INVALID
                BackendErrorCode.GROUPS_OFF, BackendErrorCode.CHANNELS_OFF -> UNAVAILABLE
                BackendErrorCode.CHANNEL_NEEDS_UPDATE -> NEEDS_UPDATE
                else -> OTHER
            }
        }
    }
}

/** Итог операции. */
public sealed interface GroupResult<out T> {
    /**
     * Удалось.
     *
     * @property value результат.
     */
    public data class Done<T>(val value: T) : GroupResult<T>

    /**
     * Не удалось.
     *
     * @property failure причина.
     */
    public data class Failed(val failure: GroupFailure) : GroupResult<Nothing>
}

/**
 * Превью ссылки группы.
 *
 * @property groupId id группы.
 * @property title название.
 * @property memberCount участников.
 * @property joinApproval вступление — с одобрением.
 * @property member я уже в группе.
 * @property kind вид: группа или канал (C-0073).
 */
public data class GroupInvitePreview(
    val groupId: String,
    val title: String,
    val memberCount: Int,
    val joinApproval: Boolean,
    val member: Boolean,
    val kind: GroupKind = GroupKind.GROUP,
)

/** Итог вступления по ссылке. */
public sealed interface GroupJoin {
    /**
     * Вступил.
     *
     * @property groupId группа.
     */
    public data class Joined(val groupId: String) : GroupJoin

    /**
     * Заявка ждёт одобрения админа.
     *
     * @property groupId группа.
     */
    public data class Pending(val groupId: String) : GroupJoin
}

/**
 * Заявка на вступление.
 *
 * @property id id заявки.
 * @property contactId моя строка контакта, если он мой контакт.
 * @property createdAt когда подана.
 */
public data class GroupJoinRequest(val id: String, val contactId: String?, val createdAt: Long)

/**
 * Жалоба для админа.
 *
 * @property id id жалобы.
 * @property messageId сообщение.
 * @property senderMemberId автор сообщения.
 * @property reporterMemberId кто пожаловался.
 * @property reason `spam` | `abuse` | `other`.
 * @property text копия текста (расшифрована); `null` — не расшифровалась.
 */
public data class GroupReport(
    val id: String,
    val messageId: String,
    val senderMemberId: String?,
    val reporterMemberId: String,
    val reason: String,
    val text: String?,
)

/** Группы. */
@Suppress("TooManyFunctions") // по действию на экран группы
public interface GroupsService {
    /** Мои группы (с диска сразу, потом с сервера). */
    public val groups: StateFlow<List<GroupEntry>>

    /** Обновление группы, даже если изменились только заявки. `null` — весь каталог. */
    public val refreshed: Flow<String?> get() = emptyFlow()

    /** Перечитать все группы с сервера. */
    public suspend fun refresh(): GroupResult<Unit>

    /** Перечитать одну группу (кадр group_changed); меня в ней больше нет — убрать из списка. */
    public suspend fun refresh(groupId: String): GroupResult<Unit>

    /** Создать группу [title] с моими контактами [contactIds]. → id группы. */
    public suspend fun create(title: String, contactIds: List<String>): GroupResult<String>

    /** Новое название. */
    public suspend fun rename(groupId: String, title: String): GroupResult<Unit>

    /** Вступление по ссылке — с одобрением админа или нет. */
    public suspend fun setJoinApproval(groupId: String, approval: Boolean): GroupResult<Unit>

    /** «Без звука» для меня. */
    public suspend fun setMuted(groupId: String, muted: Boolean): GroupResult<Unit>

    /** Таймер исчезающих сообщений группы (C-0068; владелец и админ): `0`, 86400, 604800, 2592000 секунд. */
    public suspend fun setDisappear(groupId: String, seconds: Int): GroupResult<Unit> =
        GroupResult.Failed(GroupFailure.OTHER)

    /** Фото группы (JPEG); `null` — убрать. */
    public suspend fun setPhoto(groupId: String, jpeg: ByteArray?): GroupResult<Unit>

    /** Добавить моих контактов. */
    public suspend fun addMembers(groupId: String, contactIds: List<String>): GroupResult<Unit>

    /** Удалить участника. */
    public suspend fun removeMember(groupId: String, memberId: String): GroupResult<Unit>

    /** Выйти из группы. */
    public suspend fun leave(groupId: String): GroupResult<Unit>

    /** Роль участника; [GroupRole.OWNER] — передать владение. */
    public suspend fun setRole(groupId: String, memberId: String, role: GroupRole): GroupResult<Unit>

    /** Удалить группу (владелец). */
    public suspend fun delete(groupId: String): GroupResult<Unit>

    /** Новая ссылка `https://inly.chat/g/<код>` (прежняя гаснет). */
    public suspend fun createInvite(groupId: String): GroupResult<String>

    /** Отозвать ссылку. */
    public suspend fun revokeInvite(groupId: String): GroupResult<Unit>

    /** Превью ссылки по коду. */
    public suspend fun preview(code: String): GroupResult<GroupInvitePreview>

    /** Вступить по коду ссылки. */
    public suspend fun join(code: String): GroupResult<GroupJoin>

    /** Заявки (admin/owner). */
    public suspend fun requests(groupId: String): GroupResult<List<GroupJoinRequest>>

    /** Одобрить или отклонить заявку. */
    public suspend fun decide(groupId: String, requestId: String, approve: Boolean): GroupResult<Unit>

    /** Пожаловаться на сообщение [messageId] с текстом [text]: копию видят только владелец и админы. */
    public suspend fun report(groupId: String, messageId: String, text: String?, reason: String): GroupResult<Unit>

    /** Открытые жалобы (admin/owner) с расшифрованной копией. */
    public suspend fun reports(groupId: String): GroupResult<List<GroupReport>>

    /** Разобрать жалобу: `delete` | `remove` | `dismiss`. */
    public suspend fun resolve(groupId: String, reportId: String, action: String): GroupResult<Unit>
}
