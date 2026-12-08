/*
 * FakeChatGroups.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: фейк групп для теста чата группы: одна группа под проверкой и журнал вызовов; сети и шифрования нет.
 * Зачем: чат группы читает каталог, права роли и шлёт жалобу — тесту нужны эти три вещи без сервера (правило detekt
 * «один тип на файл»: фейк живёт отдельно от GroupChatViewModelTest).
 * Связи: пользуется GroupChatViewModelTest; реализует GroupsService из :services.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupFailure
import chat.inly.messenger.services.groups.GroupInvitePreview
import chat.inly.messenger.services.groups.GroupJoin
import chat.inly.messenger.services.groups.GroupJoinRequest
import chat.inly.messenger.services.groups.GroupReport
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.groups.GroupsService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Группы под тестом. */
internal class FakeChatGroups : GroupsService {
    /** Каталог групп: группа под проверкой. */
    private val state = MutableStateFlow<List<GroupEntry>>(emptyList())

    /** Группа, которую видит чат; `null` — меня в группе больше нет. */
    var entry: GroupEntry? = null
        set(value) {
            field = value
            state.value = listOfNotNull(value)
        }

    /** Вызовы по порядку: «операция аргументы». */
    val calls: MutableList<String> = mutableListOf()

    /** Список групп для чата. */
    override val groups: StateFlow<List<GroupEntry>> = state

    /** Перечитывание списка: не проверяется. */
    override suspend fun refresh(): GroupResult<Unit> = GroupResult.Done(Unit)

    /** Перечитывание одной группы: каталог остаётся прежним. */
    override suspend fun refresh(groupId: String): GroupResult<Unit> = GroupResult.Done(Unit)

    /** Создание группы: не проверяется. */
    override suspend fun create(title: String, contactIds: List<String>): GroupResult<String> =
        GroupResult.Done(entry?.group?.id.orEmpty())

    /** Новое название: записывается вызов. */
    override suspend fun rename(groupId: String, title: String): GroupResult<Unit> = answer("rename $title")

    /** Вступление с одобрением: записывается вызов. */
    override suspend fun setJoinApproval(groupId: String, approval: Boolean): GroupResult<Unit> =
        answer("setJoinApproval $approval")

    /** «Без звука»: записывается вызов. */
    override suspend fun setMuted(groupId: String, muted: Boolean): GroupResult<Unit> = answer("setMuted $muted")

    /** Таймер исчезающих (C-0068): записывается вызов. */
    override suspend fun setDisappear(groupId: String, seconds: Int): GroupResult<Unit> =
        answer("setDisappear $seconds")

    /** Фото группы: не проверяется. */
    override suspend fun setPhoto(groupId: String, jpeg: ByteArray?): GroupResult<Unit> = answer("setPhoto")

    /** Добавление участников: не проверяется. */
    override suspend fun addMembers(groupId: String, contactIds: List<String>): GroupResult<Unit> =
        answer("addMembers $contactIds")

    /** Удаление участника: не проверяется. */
    override suspend fun removeMember(groupId: String, memberId: String): GroupResult<Unit> =
        answer("removeMember $memberId")

    /** Выход из группы: не проверяется. */
    override suspend fun leave(groupId: String): GroupResult<Unit> = answer("leave")

    /** Роль участника: не проверяется. */
    override suspend fun setRole(groupId: String, memberId: String, role: GroupRole): GroupResult<Unit> =
        answer("setRole $memberId ${role.wire}")

    /** Удаление группы: не проверяется. */
    override suspend fun delete(groupId: String): GroupResult<Unit> = answer("delete")

    /** Ссылка группы: не проверяется. */
    override suspend fun createInvite(groupId: String): GroupResult<String> = GroupResult.Done("CODE")

    /** Отзыв ссылки: не проверяется. */
    override suspend fun revokeInvite(groupId: String): GroupResult<Unit> = answer("revokeInvite")

    /** Превью ссылки: не проверяется. */
    override suspend fun preview(code: String): GroupResult<GroupInvitePreview> {
        calls += "preview $code"
        return GroupResult.Failed(GroupFailure.INVITE_INVALID)
    }

    /** Вступление по ссылке: не проверяется. */
    override suspend fun join(code: String): GroupResult<GroupJoin> = GroupResult.Done(GroupJoin.Joined(code))

    /** Заявки: не проверяются. */
    override suspend fun requests(groupId: String): GroupResult<List<GroupJoinRequest>> = GroupResult.Done(emptyList())

    /** Решение по заявке: не проверяется. */
    override suspend fun decide(groupId: String, requestId: String, approve: Boolean): GroupResult<Unit> =
        answer("decide $requestId $approve")

    /** Жалоба: записывается вызов вместе с группой, сообщением и причиной. */
    override suspend fun report(groupId: String, messageId: String, text: String?, reason: String): GroupResult<Unit> =
        answer("report $groupId $messageId $reason")

    /** Открытые жалобы: не проверяются. */
    override suspend fun reports(groupId: String): GroupResult<List<GroupReport>> = GroupResult.Done(emptyList())

    /** Разбор жалобы: не проверяется. */
    override suspend fun resolve(groupId: String, reportId: String, action: String): GroupResult<Unit> =
        answer("resolve $reportId $action")

    /** Записывает вызов [call] и отвечает успехом. */
    private fun answer(call: String): GroupResult<Unit> {
        calls += call
        return GroupResult.Done(Unit)
    }
}
