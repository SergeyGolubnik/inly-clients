/*
 * GroupInfoViewModelTest.kt
 * Inly Android · Тесты · Общение · Группы
 *
 * Что делает: проверяет «Инфо о группе»: участник без прав не видит действий админа, владелец видит роли и удаление,
 * владелец не выходит из группы без передачи владения (текст «Сначала передайте владение»), жалоба «удалить» зовёт
 * разбор с `delete`, «Без звука» и таймер исчезающих уходят на сервер (C-0068), выход закрывает экран.
 * Зачем: таблица «Права» `protocol/groups.md` и ADR-071 — ошибка в правах отдаёт управление группой не тому, а выход
 * владельца оставил бы группу без хозяина.
 * Связи: GroupInfoViewModel; фейк групп — в этом файле, контакты — FakeCommunicationService,
 * FakeCommunicationPreferences из testFixtures :services.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.presentation.DisappearLabels
import chat.inly.messenger.features.communication.groups.GroupInfoUiState
import chat.inly.messenger.features.communication.groups.GroupInfoViewModel
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupFailure
import chat.inly.messenger.services.groups.GroupInvitePreview
import chat.inly.messenger.services.groups.GroupJoin
import chat.inly.messenger.services.groups.GroupJoinRequest
import chat.inly.messenger.services.groups.GroupReport
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.groups.GroupsService
import chat.inly.messenger.services.testing.FakeCommunicationPreferences
import chat.inly.messenger.services.testing.FakeCommunicationService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты ViewModel «Инфо о группе». */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupInfoViewModelTest {
    /** Группы: одна группа «Family» с участниками, заявками и жалобами. */
    private val groups = FakeInfoGroups()

    /** Мои контакты: имена участников. */
    private val communication = FakeCommunicationService()

    /** Метки контактов на телефоне. */
    private val preferences = FakeCommunicationPreferences()

    /** Главный диспетчер — диспетчер теста. */
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        communication.mutableState.value = CommunicationState(
            contacts = listOf(Contact(id = "c1"), Contact(id = "c2")),
            isLoaded = true,
        )
        groups.entry = entry(GroupRole.OWNER)
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Участник без прав не видит действий админа: ни ролей, ни удаления, ни ссылки. */
    @Test
    fun memberWithoutRightsSeesNoAdminActions() = runTest {
        // Дано: я в группе участником.
        groups.entry = entry(GroupRole.MEMBER)

        // Когда: экран собран.
        val state = collect().uiState.value

        // Тогда: управление закрыто, действий над участниками нет.
        assertFalse(state.canManage)
        assertFalse(state.isOwner)
        assertTrue(state.members.none { it.hasActions })
        assertTrue(state.requests.isEmpty())
    }

    /** Владелец видит роли и удаление: админа снимает, участника делает админом, себя не трогает. */
    @Test
    fun ownerSeesRoleActions() = runTest {
        // Дано: я владелец.
        val state = collect().uiState.value

        // Когда: смотрим участников.
        val admin = state.members.first { it.memberId == "m2" }
        val member = state.members.first { it.memberId == "m3" }
        val me = state.members.first { it.memberId == "m1" }

        // Тогда: по таблице «Права».
        assertTrue(state.canManage)
        assertTrue(state.isOwner)
        assertEquals(UiText.Res(R.string.groups_member_me), me.title)
        assertTrue(admin.canRemove)
        assertTrue(admin.canDismissAdmin)
        assertFalse(admin.canMakeAdmin)
        assertTrue(member.canMakeAdmin)
        assertTrue(member.canTakeOwnership)
        assertFalse(me.hasActions)
    }

    /** Имя участника: метка контакта, «Вы» для себя, «Участник» без контакта. */
    @Test
    fun memberTitlesFollowLabels() = runTest {
        // Дано: у контакта «c2» есть метка.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, labels = mapOf("c2" to "Anna"))

        // Когда: экран собран.
        val members = collect().uiState.value.members

        // Тогда: метка, «Вы» и «Участник».
        assertEquals(UiText.Raw("Anna"), members.first { it.memberId == "m2" }.title)
        assertEquals(UiText.Res(R.string.groups_member_me), members.first { it.memberId == "m1" }.title)
        assertEquals(UiText.Res(R.string.groups_member_unknown), members.first { it.memberId == "m3" }.title)
    }

    /** В канале подписчик подписан своей ролью, счётчик — подписчики (C-0073). */
    @Test
    fun channelSubscriberRoleAndCount() = runTest {
        // Дано: я подписчик канала с семью подписчиками.
        groups.entry = entry(GroupRole.SUBSCRIBER, kind = GroupKind.CHANNEL, subscriberCount = 7)

        // Когда: экран собран.
        val state = collect().uiState.value

        // Тогда: признак канала, роль «Подписчик» и счётчик подписчиков.
        assertTrue(state.isChannel)
        assertEquals(7, state.subscriberCount)
        assertEquals(UiText.Plural(R.plurals.channels_subscribersCount, 7), state.countText)
        assertEquals(
            UiText.Res(R.string.channels_subscriber_role),
            state.members.first { it.memberId == "m1" }.subtitle,
        )
    }

    /** Владелец не выходит из группы без передачи владения: сервер отказывает — виден текст, экран не закрыт. */
    @Test
    fun ownerCannotLeaveWithoutTransfer() = runTest {
        // Дано: я владелец, сервер отвечает отказом.
        groups.failure = GroupFailure.OWNER_MUST_TRANSFER
        // ViewModel под проверкой.
        val viewModel = collect()

        // Когда: «Выйти из группы» и подтверждение.
        viewModel.onLeaveClick()
        advanceUntilIdle()
        assertEquals(GroupInfoUiState.Confirm.LEAVE, viewModel.uiState.value.confirm)
        viewModel.onConfirmAnswered(confirmed = true)
        advanceUntilIdle()

        // Тогда: «Сначала передайте владение», группа открыта.
        assertEquals(UiText.Res(R.string.groups_error_ownerMustTransfer), viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isFinished)
        assertNull(viewModel.uiState.value.confirm)
    }

    /** Выход из группы закрывает экран. */
    @Test
    fun leaveClosesScreen() = runTest {
        // Дано: я участник группы.
        groups.entry = entry(GroupRole.MEMBER)
        // ViewModel под проверкой.
        val viewModel = collect()

        // Когда: выход подтверждён.
        viewModel.onLeaveClick()
        viewModel.onConfirmAnswered(confirmed = true)
        advanceUntilIdle()

        // Тогда: группа покинута, экран закрывается.
        assertTrue("leave" in groups.calls)
        assertTrue(viewModel.uiState.value.isFinished)
    }

    /** Заявка не меняет состав группы. Уход с экрана прекращает запросы. */
    @Test
    fun requestChangesWithoutRosterChange() = runTest {
        // Экран владельца уже открыт, обновление другой группы его не касается.
        val viewModel = collect()
        viewModel.onAppear()
        advanceUntilIdle()
        groups.requests = listOf(GroupJoinRequest("r1", null, NOW))
        groups.refreshed.emit("other")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.requests.isEmpty())
        groups.refreshed.emit(GROUP_ID)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.requests.size)

        // Второй админ отклонил заявку. Повторно расшифровывать жалобы не нужно.
        groups.requests = emptyList()
        groups.refreshed.emit(null)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.requests.isEmpty())
        assertEquals(1, groups.calls.count { it == "reports" })
        viewModel.onDisappear()
        groups.refreshed.emit(GROUP_ID)
        advanceUntilIdle()
        assertEquals(3, groups.calls.count { it == "requests" })
    }

    /** После снятия роли старый список недоступен даже до следующего кадра. */
    @Test
    fun demotionClearsRequestsAndBlocksStaleDecision() = runTest {
        groups.requests = listOf(GroupJoinRequest("r1", null, NOW))
        // Снятие роли происходит в открытом листе.
        val viewModel = collect()
        viewModel.onAppear()
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.requests.size)
        groups.entry = entry(GroupRole.MEMBER)
        viewModel.onDecide("r1", true)
        groups.refreshed.emit(GROUP_ID)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.requests.isEmpty())
        assertTrue(groups.calls.none { it.startsWith("decide") })
        assertEquals(1, groups.calls.count { it == "requests" })
        viewModel.onDisappear()
    }

    /** Закрытый экран игнорирует ответ, даже если сеть не поддерживает отмену. */
    @Test
    fun lateRequestDoesNotRepopulateClosedSheet() = runTest {
        // Запрос ушёл до закрытия, но его ответ всё ещё в пути.
        val gate = CompletableDeferred<Unit>()
        groups.requests = listOf(GroupJoinRequest("r1", null, NOW))
        groups.beforeReply = { withContext(NonCancellable) { gate.await() } }
        // До ответа информация о группе больше не видна.
        val viewModel = collect()
        viewModel.onAppear()
        advanceUntilIdle()
        assertTrue("requests" in groups.calls)
        viewModel.onDisappear()
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.requests.isEmpty())
    }

    /** Жалоба «удалить» зовёт разбор с `delete` и уходит из списка. */
    @Test
    fun reportDeleteCallsResolveWithDelete() = runTest {
        // Дано: у админа одна жалоба.
        groups.reports = listOf(
            GroupReport(
                id = "p1",
                messageId = "msg1",
                senderMemberId = "m3",
                reporterMemberId = "m2",
                reason = "spam",
                text = null,
            ),
        )
        // ViewModel под проверкой.
        val viewModel = collect()
        viewModel.onAppear()
        advanceUntilIdle()

        // Тогда: жалоба в состоянии с текстом «Не удалось расшифровать».
        assertEquals(1, viewModel.uiState.value.reports.size)
        assertEquals(UiText.Res(R.string.groups_report_unreadable), viewModel.uiState.value.reports.single().text)
        assertEquals(UiText.Res(R.string.groups_reason_spam), viewModel.uiState.value.reports.single().reason)

        // Когда: жалоба разобрана «Удалить сообщение».
        viewModel.onResolve("p1", "delete")
        advanceUntilIdle()

        // Тогда: сервер получил `delete`, список пуст.
        assertTrue("resolve p1 delete" in groups.calls)
        assertTrue(viewModel.uiState.value.reports.isEmpty())
    }

    /** «Без звука» уходит на сервер. */
    @Test
    fun muteIsSentToServer() = runTest {
        // Дано: экран группы.
        val viewModel = collect()

        // Когда: включено «Без звука».
        viewModel.onToggleMute(true)
        advanceUntilIdle()

        // Тогда: запрос ушёл.
        assertTrue("setMuted true" in groups.calls)
    }

    /** Таймер исчезающих: выбранный срок уходит в группу, лист закрыт (C-0068). */
    @Test
    fun disappearTimerSentToGroup() = runTest {
        // Дано: экран группы, таймер выключен.
        val viewModel = collect()

        // Когда: открыт лист и выбран срок «1 день».
        viewModel.onDisappearOpen()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.disappearSheet)
        viewModel.onDisappearPick(DisappearLabels.DAY)
        advanceUntilIdle()

        // Тогда: группа получила новый срок, лист закрыт.
        assertTrue("setDisappear ${DisappearLabels.DAY}" in groups.calls)
        assertFalse(viewModel.uiState.value.disappearSheet)
    }

    /** Активная ссылка с сервера видна при повторном входе (есть «Отозвать»), но «Поделиться» сама не открывается. */
    @Test
    fun serverInviteShowsRevokeWithoutShare() = runTest {
        // Дано: у группы на сервере уже есть ссылка, я владелец.
        groups.entry = entry(GroupRole.OWNER).let { it.copy(group = it.group.copy(inviteUrl = SERVER_INVITE)) }
        val viewModel = collect()

        // Тогда: ссылка активна, окна «Поделиться» нет.
        assertEquals(SERVER_INVITE, viewModel.uiState.value.inviteUrl)
        assertNull(viewModel.uiState.value.shareUrl)

        // Когда: ссылку отозвали.
        viewModel.onRevokeInvite()
        advanceUntilIdle()

        // Тогда: «Отозвать» больше нет, хотя каталог ещё помнит ссылку.
        assertNull(viewModel.uiState.value.inviteUrl)
    }

    /** ViewModel с подпиской на состояние: поток живёт, пока идёт тест. */
    private fun TestScope.collect(): GroupInfoViewModel {
        // ViewModel под проверкой.
        val viewModel = GroupInfoViewModel(
            groupId = GROUP_ID,
            groups = groups,
            communication = communication,
            preferences = preferences,
        )
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        advanceUntilIdle()
        return viewModel
    }

    /** Группа «Family» с тремя участниками: я, админ и участник; [myRole] — моя роль. */
    private fun entry(
        myRole: GroupRole,
        kind: GroupKind = GroupKind.GROUP,
        subscriberCount: Int = 0,
    ): GroupEntry = GroupEntry(
        group = Group(
            id = GROUP_ID,
            title = "Family",
            photoVersion = null,
            myRole = myRole,
            myMemberId = "m1",
            joinApproval = true,
            muted = false,
            memberCount = 3,
            createdAt = NOW,
            kind = kind,
            subscriberCount = subscriberCount,
        ),
        members = listOf(
            // Я, админ и участник: у каждого ключи на одном телефоне.
            member(memberId = "m1", role = myRole, contactId = "c1", me = true),
            member(memberId = "m2", role = GroupRole.ADMIN, contactId = "c2", me = false),
            member(memberId = "m3", role = GroupRole.MEMBER, contactId = null, me = false),
        ),
    )

    /** Участник группы [memberId] с ролью [role]: ключи на одном телефоне, фото нет. */
    private fun member(memberId: String, role: GroupRole, contactId: String?, me: Boolean): GroupMember =
        GroupMember(
            memberId = memberId,
            role = role,
            contactId = contactId,
            me = me,
            avatarVersion = null,
            devices = listOf(DEVICE_NO),
        )

    /** Значения тестов. */
    private companion object {
        /** id группы под проверкой. */
        const val GROUP_ID = "ab12"

        /** Время создания группы, секунды Unix. */
        const val NOW = 1_790_000_000L

        /** Ссылка группы, которую помнит сервер. */
        const val SERVER_INVITE = "https://inly.chat/g/SERVER01"

        /** Номер устройства участника: ключи лежат на одном телефоне. */
        const val DEVICE_NO = 1
    }

    /** Группы в памяти: одна группа с участниками, заявки и жалобы по заказу теста. */
    private class FakeInfoGroups : GroupsService {
        /** Событие каталога без обязательной смены состава. */
        override val refreshed = MutableSharedFlow<String?>()

        /** Список групп каталога: публикуется при смене группы. */
        private val state = MutableStateFlow<List<GroupEntry>>(emptyList())

        /** Группа, которую видит каталог; `null` — группы нет. */
        var entry: GroupEntry? = null
            set(value) {
                field = value
                state.value = listOfNotNull(value)
            }

        /** Заявки, которые вернёт сервер. */
        var requests: List<GroupJoinRequest> = emptyList()

        /** Задержка уже сформированного ответа. */
        var beforeReply: suspend () -> Unit = {}

        /** Жалобы, которые вернёт сервер. */
        var reports: List<GroupReport> = emptyList()

        /** Пока задана, любая операция заканчивается этой причиной. */
        var failure: GroupFailure? = null

        /** Вызовы по порядку: «операция аргументы». */
        val calls: MutableList<String> = mutableListOf()

        /** Список групп: группа под проверкой. */
        override val groups: StateFlow<List<GroupEntry>> = state

        /** Перечитывание списка: группа под проверкой. */
        override suspend fun refresh(): GroupResult<Unit> {
            calls += "refresh"
            return GroupResult.Done(Unit)
        }

        /** Перечитывание одной группы: каталог получает группу под проверкой. */
        override suspend fun refresh(groupId: String): GroupResult<Unit> {
            calls += "refresh $groupId"
            // Группа, которую каталог получит после перечитывания.
            val fresh = entry
            state.value = listOfNotNull(fresh)
            return GroupResult.Done(Unit)
        }

        /** Создание группы: не проверяется здесь. */
        override suspend fun create(title: String, contactIds: List<String>): GroupResult<String> =
            GroupResult.Done(GROUP_ID)

        /** Новое название: записывается вызов. */
        override suspend fun rename(groupId: String, title: String): GroupResult<Unit> = answer("rename $title")

        /** Вступление с одобрением: не проверяется здесь. */
        override suspend fun setJoinApproval(groupId: String, approval: Boolean): GroupResult<Unit> =
            answer("setJoinApproval $approval")

        /** «Без звука»: записывается вызов. */
        override suspend fun setMuted(groupId: String, muted: Boolean): GroupResult<Unit> = answer("setMuted $muted")

        /** Таймер исчезающих (C-0068): записывается вызов. */
        override suspend fun setDisappear(groupId: String, seconds: Int): GroupResult<Unit> =
            answer("setDisappear $seconds")

        /** Фото группы: не проверяется здесь. */
        override suspend fun setPhoto(groupId: String, jpeg: ByteArray?): GroupResult<Unit> = answer("setPhoto")

        /** Добавление участников: не проверяется здесь. */
        override suspend fun addMembers(groupId: String, contactIds: List<String>): GroupResult<Unit> =
            answer("addMembers $contactIds")

        /** Удаление участника: не проверяется здесь. */
        override suspend fun removeMember(groupId: String, memberId: String): GroupResult<Unit> =
            answer("removeMember $memberId")

        /** Выход из группы: записывается вызов. */
        override suspend fun leave(groupId: String): GroupResult<Unit> = answer("leave")

        /** Роли: записывается вызов. */
        override suspend fun setRole(groupId: String, memberId: String, role: GroupRole): GroupResult<Unit> =
            answer("setRole $memberId $role")

        /** Удаление группы: не проверяется здесь. */
        override suspend fun delete(groupId: String): GroupResult<Unit> = answer("delete")

        /** Ссылка группы: ссылка образца. */
        override suspend fun createInvite(groupId: String): GroupResult<String> = answerValue(
            "createInvite",
            INVITE_URL,
        )

        /** Отзыв ссылки: не проверяется здесь. */
        override suspend fun revokeInvite(groupId: String): GroupResult<Unit> = answer("revokeInvite")

        /** Превью ссылки: не проверяется здесь. */
        override suspend fun preview(code: String): GroupResult<GroupInvitePreview> = answerValue(
            "preview",
            GroupInvitePreview(GROUP_ID, "Family", 3, joinApproval = true, member = false),
        )

        /** Вступление по ссылке: не проверяется здесь. */
        override suspend fun join(code: String): GroupResult<GroupJoin> =
            answerValue("join", GroupJoin.Joined(GROUP_ID))

        /** Заявки: заготовленный список. */
        override suspend fun requests(groupId: String): GroupResult<List<GroupJoinRequest>> =
            answerValue("requests", requests).also { beforeReply() }

        /** Решение по заявке: записывается вызов. */
        override suspend fun decide(groupId: String, requestId: String, approve: Boolean): GroupResult<Unit> =
            answer("decide $requestId $approve")

        /** Жалоба: не проверяется здесь. */
        override suspend fun report(
            groupId: String,
            messageId: String,
            text: String?,
            reason: String,
        ): GroupResult<Unit> = answer("report $messageId")

        /** Жалобы: заготовленный список. */
        override suspend fun reports(groupId: String): GroupResult<List<GroupReport>> = answerValue(
            "reports",
            reports,
        )

        /** Разбор жалобы: записывается вызов. */
        override suspend fun resolve(groupId: String, reportId: String, action: String): GroupResult<Unit> =
            answer("resolve $reportId $action")

        /** Операция без значения: вызов записан, отказа нет. */
        private fun answer(call: String): GroupResult<Unit> {
            calls += call
            return failure?.let { GroupResult.Failed(it) } ?: GroupResult.Done(Unit)
        }

        /** Операция со значением: вызов записан, отказа нет. */
        private fun <T> answerValue(call: String, value: T): GroupResult<T> {
            calls += call
            return failure?.let { GroupResult.Failed(it) } ?: GroupResult.Done(value)
        }

        /** Значения фейка. */
        private companion object {
            /** Ссылка группы, которую вернёт создание ссылки. */
            const val INVITE_URL = "https://inly.chat/g/7K2M9QXA"
        }
    }
}
