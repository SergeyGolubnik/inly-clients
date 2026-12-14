/*
 * GroupCreateViewModelTest.kt
 * Inly Android · Тесты · Общение · Группы
 *
 * Что делает: проверяет создание группы: заблокированные и удалённые контакты не показываются, «Создать» неактивно без
 * названия, название обрезается до 64 символов, создание открывает чат группы ключом `g:<id>`, отказ сервера виден
 * текстом.
 * Зачем: ключ чата группы — общий с лентой и историей (C-0051, ADR-071); «Создать» без названия отправило бы пустую
 * группу, а заблокированному участнику нельзя отправить конверты.
 * Связи: GroupCreateViewModel; фейк групп — в этом файле, контакты — FakeCommunicationService,
 * FakeCommunicationPreferences из testFixtures :services.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.groups.GroupCreateUiState
import chat.inly.messenger.features.communication.groups.GroupCreateViewModel
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.groups.GroupRole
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты ViewModel создания группы. */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupCreateViewModelTest {
    /** Группы: создание отвечает заготовленным id или заданной причиной отказа. */
    private val groups = FakeCreateGroups()

    /** Контакты: кого можно добавить. */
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
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Заблокированный и удаливший данные контакты в списке выбора не показываются. */
    @Test
    fun blockedAndDeletedContactsAreHidden() = runTest {
        // Дано: три контакта, один заблокирован, один удалил данные.
        communication.mutableState.value = CommunicationState(
            contacts = listOf(
                Contact(id = "c1"),
                Contact(id = "c2", blocked = true),
                Contact(id = "c3", deleted = true),
            ),
            isLoaded = true,
        )

        // Когда: экран собран.
        val state = collect().uiState.value

        // Тогда: в выборе только живой контакт.
        assertEquals(listOf("c1"), state.contacts.map { it.id })
        assertEquals(GroupCreateUiState.Step.MEMBERS, state.step)
    }

    /** Без отмеченных контактов «Далее» ведёт к названию: канал или группа наполняются по ссылке (C-0073). */
    @Test
    fun continueWithoutContacts() = runTest {
        // Дано: экран без отмеченных контактов.
        val viewModel = collect()

        // Когда: «Далее».
        viewModel.onContinue()
        advanceUntilIdle()

        // Тогда: шаг названия.
        assertEquals(GroupCreateUiState.Step.TITLE, viewModel.uiState.value.step)
    }

    /** «Создать» неактивно, пока название пустое или из одних пробелов. */
    @Test
    fun createButtonIsOffWithoutTitle() = runTest {
        // Дано: экран на шаге названия.
        val viewModel = collect()
        viewModel.onToggleContact("c1")
        viewModel.onContinue()
        advanceUntilIdle()

        // Тогда: без названия создавать нечего.
        assertFalse(viewModel.uiState.value.canCreate)

        // Когда: введены одни пробелы.
        viewModel.onTitleChange("   ")
        advanceUntilIdle()

        // Тогда: всё ещё нельзя.
        assertFalse(viewModel.uiState.value.canCreate)

        // Когда: название введено.
        viewModel.onTitleChange("Family")
        advanceUntilIdle()

        // Тогда: «Создать» доступно.
        assertTrue(viewModel.uiState.value.canCreate)
    }

    /** Название длиннее 64 символов не принимается: предел протокола. */
    @Test
    fun titleIsCutToProtocolLimit() = runTest {
        // Дано: экран создания.
        val viewModel = collect()

        // Когда: введено 70 символов.
        viewModel.onTitleChange("A".repeat(PROTOCOL_TITLE_LIMIT + 6))
        advanceUntilIdle()

        // Тогда: осталось 64.
        assertEquals(PROTOCOL_TITLE_LIMIT, viewModel.uiState.value.title.length)
    }

    /** Создание открывает чат группы: ключ чата `g:<id>`, на сервер уходят название и отмеченные контакты. */
    @Test
    fun createOpensGroupChat() = runTest {
        // Дано: экран с отмеченным контактом и названием.
        val viewModel = collect()
        viewModel.onToggleContact("c1")
        viewModel.onContinue()
        viewModel.onTitleChange("Family")
        advanceUntilIdle()

        // Когда: нажато «Создать».
        viewModel.onCreate()
        advanceUntilIdle()

        // Тогда: группа создана, чат открывается по ключу группы.
        assertEquals(listOf("create Family [c1]"), groups.calls)
        assertEquals(GroupChat.key(GROUP_ID), viewModel.uiState.value.chatKey)
        assertNull(viewModel.uiState.value.error)

        // Когда: чат открыт.
        viewModel.onChatOpened()
        advanceUntilIdle()

        // Тогда: повторно он не открывается.
        assertNull(viewModel.uiState.value.chatKey)
    }

    /** Отказ сервера виден текстом: 50 участников — «Не больше 50 участников», чат не открывается. */
    @Test
    fun failureIsShownAsText() = runTest {
        // Дано: сервер отвечает, что группа полна.
        groups.failure = GroupFailure.FULL
        // ViewModel под проверкой.
        val viewModel = collect()
        viewModel.onToggleContact("c1")
        viewModel.onContinue()
        viewModel.onTitleChange("Family")
        advanceUntilIdle()

        // Когда: нажато «Создать».
        viewModel.onCreate()
        advanceUntilIdle()

        // Тогда: текст отказа, чат не открыт.
        assertEquals(UiText.Res(R.string.groups_error_full), viewModel.uiState.value.error)
        assertNull(viewModel.uiState.value.chatKey)
        assertFalse(viewModel.uiState.value.isBusy)
    }

    /** ViewModel с подпиской на состояние: поток живёт, пока идёт тест. */
    private fun TestScope.collect(): GroupCreateViewModel {
        // ViewModel под проверкой.
        val viewModel = GroupCreateViewModel(groups = groups, communication = communication, preferences = preferences)
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        advanceUntilIdle()
        return viewModel
    }

    /** Значения тестов. */
    private companion object {
        /** id группы, которую вернёт создание. */
        const val GROUP_ID = "ab12"

        /** Предел названия группы в протоколе. */
        const val PROTOCOL_TITLE_LIMIT = 64
    }

    /** Группы в памяти: создание записывает вызов и отвечает заготовленным id или причиной отказа. */
    private class FakeCreateGroups : GroupsService {
        /** Список групп: создание его не меняет. */
        override val groups: StateFlow<List<GroupEntry>> = MutableStateFlow(emptyList())

        /** Вызовы по порядку: «операция аргументы». */
        val calls: MutableList<String> = mutableListOf()

        /** Пока задана, создание заканчивается этой причиной. */
        var failure: GroupFailure? = null

        /** Создание группы: id группы или причина отказа. */
        override suspend fun create(title: String, contactIds: List<String>): GroupResult<String> {
            calls += "create $title $contactIds"
            return failure?.let { GroupResult.Failed(it) } ?: GroupResult.Done(GROUP_ID)
        }

        /** Перечитывание списка: пусто. */
        override suspend fun refresh(): GroupResult<Unit> = GroupResult.Done(Unit)

        /** Перечитывание одной группы: пусто. */
        override suspend fun refresh(groupId: String): GroupResult<Unit> = GroupResult.Done(Unit)

        /** Новое название: не проверяется здесь. */
        override suspend fun rename(groupId: String, title: String): GroupResult<Unit> = GroupResult.Done(Unit)

        /** Вступление с одобрением: не проверяется здесь. */
        override suspend fun setJoinApproval(groupId: String, approval: Boolean): GroupResult<Unit> =
            GroupResult.Done(Unit)

        /** «Без звука»: не проверяется здесь. */
        override suspend fun setMuted(groupId: String, muted: Boolean): GroupResult<Unit> = GroupResult.Done(Unit)

        /** Фото группы: не проверяется здесь. */
        override suspend fun setPhoto(groupId: String, jpeg: ByteArray?): GroupResult<Unit> = GroupResult.Done(Unit)

        /** Добавление участников: не проверяется здесь. */
        override suspend fun addMembers(groupId: String, contactIds: List<String>): GroupResult<Unit> =
            GroupResult.Done(Unit)

        /** Удаление участника: не проверяется здесь. */
        override suspend fun removeMember(groupId: String, memberId: String): GroupResult<Unit> = GroupResult.Done(Unit)

        /** Выход из группы: не проверяется здесь. */
        override suspend fun leave(groupId: String): GroupResult<Unit> = GroupResult.Done(Unit)

        /** Роли: не проверяются здесь. */
        override suspend fun setRole(groupId: String, memberId: String, role: GroupRole): GroupResult<Unit> =
            GroupResult.Done(Unit)

        /** Удаление группы: не проверяется здесь. */
        override suspend fun delete(groupId: String): GroupResult<Unit> = GroupResult.Done(Unit)

        /** Ссылка группы: не проверяется здесь. */
        override suspend fun createInvite(groupId: String): GroupResult<String> = GroupResult.Done(INVITE_URL)

        /** Отзыв ссылки: не проверяется здесь. */
        override suspend fun revokeInvite(groupId: String): GroupResult<Unit> = GroupResult.Done(Unit)

        /** Превью ссылки: не проверяется здесь. */
        override suspend fun preview(code: String): GroupResult<GroupInvitePreview> = GroupResult.Done(
            GroupInvitePreview(GROUP_ID, "Family", 2, joinApproval = false, member = false),
        )

        /** Вступление по ссылке: не проверяется здесь. */
        override suspend fun join(code: String): GroupResult<GroupJoin> = GroupResult.Done(GroupJoin.Joined(GROUP_ID))

        /** Заявки: не проверяются здесь. */
        override suspend fun requests(groupId: String): GroupResult<List<GroupJoinRequest>> =
            GroupResult.Done(emptyList())

        /** Решение по заявке: не проверяется здесь. */
        override suspend fun decide(groupId: String, requestId: String, approve: Boolean): GroupResult<Unit> =
            GroupResult.Done(Unit)

        /** Жалоба: не проверяется здесь. */
        override suspend fun report(
            groupId: String,
            messageId: String,
            text: String?,
            reason: String,
        ): GroupResult<Unit> = GroupResult.Done(Unit)

        /** Жалобы: не проверяются здесь. */
        override suspend fun reports(groupId: String): GroupResult<List<GroupReport>> = GroupResult.Done(emptyList())

        /** Разбор жалобы: не проверяется здесь. */
        override suspend fun resolve(groupId: String, reportId: String, action: String): GroupResult<Unit> =
            GroupResult.Done(Unit)

        /** Значения фейка. */
        private companion object {
            /** Ссылка группы, которую вернёт создание ссылки. */
            const val INVITE_URL = "https://inly.chat/g/7K2M9QXA"
        }
    }
}
