/*
 * GroupJoinPreviewMappingTest.kt
 * Inly Android · Тесты · Службы · Группы
 *
 * Что делает: проверяет маппинг превью ссылки `GET /v1/groups/join/{code}`: `kind: channel` — канал,
 * без `kind` — группа (C-0073, protocol/channels.md). Проверяет доступ после повторного чтения каталога.
 * Зачем: по ссылке видно, вступаешь в канал или в группу, и экран вступления показывает нужные тексты.
 * Связи: GroupDirectory (реализует GroupsService), GroupJoinPreviewDto → GroupInvitePreview; фейк GroupsBackend.
 */

package chat.inly.messenger.services.groups

import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Тесты превью ссылки и членства в каталоге. */
class GroupJoinPreviewMappingTest {
    /** `kind: channel` в ответе сервера даёт канал в модели. */
    @Test
    fun previewKindChannelMapsToChannel() = runTest {
        // Каталог с одним превью канала по ссылке.
        val directory = GroupDirectory(FakeGroups(kind = "channel"), null, null)

        // Когда: читается превью ссылки.
        val result = directory.preview(CODE)

        // Тогда: вид — канал.
        assertEquals(
            GroupResult.Done(GroupInvitePreview(GROUP_ID, "News", 3, false, false, GroupKind.CHANNEL)),
            result,
        )
    }

    /** Без поля `kind` превью считается группой. */
    @Test
    fun previewWithoutKindMapsToGroup() = runTest {
        // Каталог с превью старого сервера без вида.
        val directory = GroupDirectory(FakeGroups(kind = null), null, null)

        // Когда: читается превью ссылки.
        val result = directory.preview(CODE)

        // Тогда: вид — группа.
        assertEquals(
            GroupResult.Done(GroupInvitePreview(GROUP_ID, "News", 3, false, false, GroupKind.GROUP)),
            result,
        )
    }

    /** Сбой сети после получения списка не стирает плашку. Явный отказ отменяет членство. */
    @Test
    fun partialCatalogOnlyInvalidatesCallOnDenial() = runTest {
        // Первая загрузка подтверждает вступление.
        val backend = FakeGroups(kind = null)
        val directory = GroupDirectory(backend, null, null)
        val changes = mutableListOf<String>()
        directory.onMembershipChanged = { changes += it }
        directory.refresh()
        assertEquals(listOf(GROUP_ID), changes)

        // При следующем запросе не удалось получить только состав.
        backend.detailFailure = BackendError.Network
        directory.refresh()
        assertEquals(GROUP_ID, directory.groups.value.single().group.id)
        assertEquals(listOf(GROUP_ID), changes)
        backend.detailFailure = BackendError.Http(404, BackendErrorCode.GROUP_NOT_FOUND, "gone")
        directory.refresh()
        assertEquals(emptyList<GroupEntry>(), directory.groups.value)
        assertEquals(listOf(GROUP_ID, GROUP_ID), changes)
    }

    /** Значения тестов. */
    private companion object {
        /** id группы под проверкой. */
        const val GROUP_ID = "ab12"

        /** Код ссылки под проверкой. */
        const val CODE = "7K2M9QXA"
    }

    /**
     * Сервер групп: каталог и превью ссылки.
     *
     * @property kind вид из ответа сервера; `null` — поле не пришло.
     */
    private class FakeGroups(private val kind: String?) : GroupsBackend {
        /** Превью ссылки с заданным видом (`null` — поле не пришло). */
        override suspend fun preview(code: String): BackendResult<GroupJoinPreviewDto> =
            BackendResult.Success(
                GroupJoinPreviewDto(
                    groupId = GROUP_ID,
                    title = "News",
                    kind = kind,
                    memberCount = 3,
                    joinApproval = false,
                    member = false,
                ),
            )

        /** Группа, доступная при запросе списка. */
        private val group = GroupDto(GROUP_ID, "News", myMemberId = "me", kind = kind)

        /** Ошибка только при обращении за подробностями. */
        var detailFailure: BackendError? = null

        /** Успешный список независимо от запроса состава. */
        override suspend fun list(): BackendResult<List<GroupDto>> = BackendResult.Success(listOf(group))

        /** В ответе либо группа, либо запланированная ошибка. */
        override suspend fun get(id: String): BackendResult<GroupViewDto> =
            detailFailure?.let { BackendResult.Failure(it) } ?: BackendResult.Success(GroupViewDto(group, emptyList()))

        /** Создание не проверяется. */
        override suspend fun create(
            clientId: String,
            title: String,
            contactIds: List<String>,
        ): BackendResult<GroupDto> = unused()

        /** Правка не проверяется. */
        override suspend fun update(
            id: String,
            title: String?,
            joinApproval: Boolean?,
            muted: Boolean?,
            disappearS: Int?,
        ): BackendResult<GroupDto> = unused()

        /** Удаление не проверяется. */
        override suspend fun delete(id: String): BackendResult<Unit> = unused()

        /** Фото не проверяется. */
        override suspend fun setPhoto(id: String, jpeg: ByteArray?): BackendResult<Unit> = unused()

        /** Добавление участников не проверяется. */
        override suspend fun addMembers(id: String, contactIds: List<String>): BackendResult<Unit> = unused()

        /** Удаление участника не проверяется. */
        override suspend fun removeMember(id: String, memberId: String): BackendResult<Unit> = unused()

        /** Роль не проверяется. */
        override suspend fun setRole(id: String, memberId: String, role: String): BackendResult<Unit> = unused()

        /** Ссылка не проверяется. */
        override suspend fun invite(id: String, revoke: Boolean): BackendResult<GroupInviteDto?> = unused()

        /** Вступление не проверяется. */
        override suspend fun join(code: String): BackendResult<GroupJoinDto> = unused()

        /** Заявки не проверяются. */
        override suspend fun requests(id: String): BackendResult<List<GroupRequestDto>> = unused()

        /** Решение по заявке не проверяется. */
        override suspend fun decide(id: String, requestId: String, approve: Boolean): BackendResult<Unit> = unused()

        /** Жалоба не проверяется. */
        override suspend fun report(
            id: String,
            messageId: String,
            reason: String,
            envelopes: List<EnvelopeOutDto>,
        ): BackendResult<Unit> = unused()

        /** Жалобы не проверяются. */
        override suspend fun reports(id: String): BackendResult<List<GroupReportDto>> = unused()

        /** Разбор жалобы не проверяется. */
        override suspend fun resolve(id: String, reportId: String, action: String): BackendResult<Unit> = unused()

        /** Отказ сети для непроверяемых маршрутов. */
        private fun <T> unused(): BackendResult<T> = BackendResult.Failure(BackendError.Network)
    }
}
