/*
 * PreviewGroups.kt
 * Inly Android · Общение · Превью · Группы
 *
 * Что делает: отдаёт группу превью без сети: одна группа с участниками, любое действие отвечает успехом, ссылка и
 * превью ссылки — заготовленные.
 * Зачем: превью экранов групп не ходят в сеть и не трогают диск (conventions §11, ERR-0012); фейки из testFixtures
 * :services в main не подключаются, поэтому здесь своя лёгкая заглушка.
 * Связи: создаёт CommunicationPreviewData; реализует GroupsService.
 */

package chat.inly.messenger.features.communication.preview

import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupInvitePreview
import chat.inly.messenger.services.groups.GroupJoin
import chat.inly.messenger.services.groups.GroupJoinRequest
import chat.inly.messenger.services.groups.GroupReport
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.groups.GroupsService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Группы без сети для превью.
 *
 * @property entry группа превью с участниками.
 */
@Suppress("TooManyFunctions") // заглушка повторяет все функции интерфейса GroupsService
internal class PreviewGroups(private val entry: GroupEntry) : GroupsService {
    /** Каталог групп: группа превью. */
    override val groups: StateFlow<List<GroupEntry>> = MutableStateFlow(listOf(entry))

    /** Перечитывание списка: ничего не меняется. */
    override suspend fun refresh(): GroupResult<Unit> = GroupResult.Done(Unit)

    /** Перечитывание одной группы: ничего не меняется. */
    override suspend fun refresh(groupId: String): GroupResult<Unit> = GroupResult.Done(Unit)

    /** Создание группы: id группы превью. */
    override suspend fun create(title: String, contactIds: List<String>): GroupResult<String> =
        GroupResult.Done(entry.group.id)

    /** Новое название: успех. */
    override suspend fun rename(groupId: String, title: String): GroupResult<Unit> = GroupResult.Done(Unit)

    /** Вступление с одобрением: успех. */
    override suspend fun setJoinApproval(groupId: String, approval: Boolean): GroupResult<Unit> =
        GroupResult.Done(Unit)

    /** «Без звука»: успех. */
    override suspend fun setMuted(groupId: String, muted: Boolean): GroupResult<Unit> = GroupResult.Done(Unit)

    /** Фото группы: успех. */
    override suspend fun setPhoto(groupId: String, jpeg: ByteArray?): GroupResult<Unit> = GroupResult.Done(Unit)

    /** Добавление участников: успех. */
    override suspend fun addMembers(groupId: String, contactIds: List<String>): GroupResult<Unit> =
        GroupResult.Done(Unit)

    /** Удаление участника: успех. */
    override suspend fun removeMember(groupId: String, memberId: String): GroupResult<Unit> = GroupResult.Done(Unit)

    /** Выход из группы: успех. */
    override suspend fun leave(groupId: String): GroupResult<Unit> = GroupResult.Done(Unit)

    /** Роли: успех. */
    override suspend fun setRole(groupId: String, memberId: String, role: GroupRole): GroupResult<Unit> =
        GroupResult.Done(Unit)

    /** Удаление группы: успех. */
    override suspend fun delete(groupId: String): GroupResult<Unit> = GroupResult.Done(Unit)

    /** Ссылка группы: заготовленная. */
    override suspend fun createInvite(groupId: String): GroupResult<String> = GroupResult.Done(INVITE_URL)

    /** Отзыв ссылки: успех. */
    override suspend fun revokeInvite(groupId: String): GroupResult<Unit> = GroupResult.Done(Unit)

    /** Превью ссылки: группа превью. */
    override suspend fun preview(code: String): GroupResult<GroupInvitePreview> = GroupResult.Done(
        GroupInvitePreview(
            groupId = entry.group.id,
            title = entry.group.title,
            memberCount = entry.group.memberCount,
            joinApproval = true,
            member = false,
        ),
    )

    /** Вступление по ссылке: вступил. */
    override suspend fun join(code: String): GroupResult<GroupJoin> = GroupResult.Done(GroupJoin.Joined(entry.group.id))

    /** Заявки: пусто. */
    override suspend fun requests(groupId: String): GroupResult<List<GroupJoinRequest>> = GroupResult.Done(emptyList())

    /** Решение по заявке: успех. */
    override suspend fun decide(groupId: String, requestId: String, approve: Boolean): GroupResult<Unit> =
        GroupResult.Done(Unit)

    /** Жалоба: успех. */
    override suspend fun report(
        groupId: String,
        messageId: String,
        text: String?,
        reason: String,
    ): GroupResult<Unit> = GroupResult.Done(Unit)

    /** Жалобы: пусто. */
    override suspend fun reports(groupId: String): GroupResult<List<GroupReport>> = GroupResult.Done(emptyList())

    /** Разбор жалобы: успех. */
    override suspend fun resolve(groupId: String, reportId: String, action: String): GroupResult<Unit> =
        GroupResult.Done(Unit)

    /** Значения заглушки. */
    private companion object {
        /** Ссылка группы превью. */
        const val INVITE_URL = "https://inly.chat/g/7K2M9QXA"
    }
}
