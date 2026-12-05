/*
 * GroupChatViewModelTest.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: проверяет чат группы (ключ `g:<id>`): шапка — название и число участников вместо «в сети» и звонков, имя
 * отправителя над сообщением (метка контакта, его имя из содержимого, «Участник») и только у первого подряд,
 * «Удалить у всех» чужого — только админу, «Пожаловаться» зовёт report с причиной, а удалённая группа остаётся
 * историей без композера.
 * Зачем: C-0051 Ф3б, таблица «Права» `protocol/groups.md` и ADR-071: ошибка в правах отдаёт управление группой не
 * тому, а неверное имя отправителя путает людей в переписке.
 * Связи: ChatViewModel; фейк групп — FakeChatGroups (свой файл), сообщения и контакты — ChatRig (фейки :services).
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.messages.MessagesState
import chat.inly.messenger.services.testing.FakeAvatarService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

/** Тесты чата группы. */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupChatViewModelTest {
    /** Чат под тестом: сообщения, контакты и метки из фейков. */
    private val rig = ChatRig()

    /** Группы: одна группа под проверкой. */
    private val groups = FakeChatGroups()

    /** Главный диспетчер — немедленный диспетчер теста. */
    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** В группе шапка — название и число участников, звонков нет, писать можно. */
    @Test
    fun groupHeaderShowsMembersWithoutCalls() = runTest {
        // Дано: я участник группы из трёх человек.
        groups.entry = entry(GroupRole.MEMBER)

        // Когда: чат группы открыт.
        val model = model().also { collect(it) }
        val state = model.uiState.value

        // Тогда: название, «3 участника», звонка нет, композер на месте.
        assertEquals(UiText.Raw(GROUP_TITLE), state.header.name)
        assertEquals(UiText.Plural(R.plurals.groups_memberCount, MEMBERS), state.header.subtitle)
        assertFalse(state.canCall)
        assertTrue(state.canWrite)
        assertFalse(state.hidesComposer)
    }

    /** Имя отправителя: метка моего контакта, иначе его имя из содержимого, иначе «Участник». */
    @Test
    fun senderNamesComeFromContactsThenContent() = runTest {
        // Дано: сообщения от контакта, от чужого с именем и от чужого без имени.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(
                GROUP_CHAT to listOf(
                    message(id = "m10", sender = "m2"),
                    message(id = "m11", sender = "m3", name = "Петя"),
                    message(id = "m12", sender = "m4"),
                ),
            ),
        )
        groups.entry = entry(GroupRole.MEMBER)

        // Когда: лента собрана.
        val model = model().also { collect(it) }

        // Тогда: метка контакта, имя из содержимого и «Участник».
        assertEquals(UiText.Raw("Боб"), row(model, "m10").senderName)
        assertEquals(UiText.Raw("Петя"), row(model, "m11").senderName)
        assertEquals(UiText.Res(R.string.groups_member_unknown), row(model, "m12").senderName)
    }

    /** Подряд идущие от одного участника показывают имя только у первого. */
    @Test
    fun consecutiveMessagesShowSenderOnce() = runTest {
        // Дано: два сообщения подряд от одного участника.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(GROUP_CHAT to listOf(message(id = "m10", sender = "m2"))),
        )
        groups.entry = entry(GroupRole.MEMBER)
        // Модель чата под тестом.
        val model = model().also { collect(it) }

        // Когда: пришло ещё одно сообщение от него же.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(GROUP_CHAT to listOf(message(id = "m10", sender = "m2"), message(id = "m11", sender = "m2"))),
        )

        // Тогда: имя только у первого.
        assertEquals(UiText.Raw("Боб"), row(model, "m10").senderName)
        assertNull(row(model, "m11").senderName)
    }

    /** «Удалить у всех» чужого сообщения — только у админа; пожаловаться можно на любое чужое. */
    @Test
    fun deleteForEveryoneOfOthersOnlyForAdmin() = runTest {
        // Дано: чужое сообщение и своё.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(
                GROUP_CHAT to listOf(
                    message(id = "m10", sender = "m2"),
                    message(id = "s1", sender = "m1", outgoing = true),
                ),
            ),
        )

        // Когда: я участник без прав.
        groups.entry = entry(GroupRole.MEMBER)
        // Модель чата под тестом: я участник.
        val asMember = model().also { collect(it) }

        // Тогда: чужое удалить у всех нельзя, пожаловаться — можно, своё — можно.
        assertFalse(row(asMember, "m10").canDeleteForEveryone)
        assertTrue(row(asMember, "m10").canReport)
        assertTrue(row(asMember, "s1").canDeleteForEveryone)
        assertFalse(row(asMember, "s1").canReport)
        assertFalse(row(asMember, "m10").canPin)

        // Когда: я админ группы.
        groups.entry = entry(GroupRole.ADMIN)
        // Модель чата под тестом: я админ.
        val asAdmin = model().also { collect(it) }

        // Тогда: чужое удалить у всех и закрепить можно, править чужое — нет.
        assertTrue(row(asAdmin, "m10").canDeleteForEveryone)
        assertTrue(row(asAdmin, "m10").canPin)
        assertFalse(row(asAdmin, "m10").canEdit)
    }

    /** «Пожаловаться» зовёт report группы с выбранной причиной и говорит «Жалоба отправлена». */
    @Test
    fun reportSendsReasonToGroup() = runTest {
        // Дано: чужое сообщение в группе.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(GROUP_CHAT to listOf(message(id = "m10", sender = "m2"))),
        )
        groups.entry = entry(GroupRole.MEMBER)
        // Модель чата под тестом.
        val model = model().also { collect(it) }

        // Когда: выбрана причина «спам».
        model.menu.onAskReport(row(model, "m10"))
        assertEquals("m10", model.uiState.value.reportTarget?.messageId)
        model.menu.onReport("spam")

        // Тогда: жалоба ушла в группу с причиной, лист закрыт, уведомление — успех.
        assertEquals(listOf("report $GROUP m10 spam"), groups.calls)
        assertNull(model.uiState.value.reportTarget)
        assertEquals(UiText.Res(R.string.groups_report_sent), model.uiState.value.notice?.text)
    }

    /** Меня удалили из группы: подпись «Вы больше не участник», композера нет, история видна. */
    @Test
    fun removedGroupKeepsHistoryWithoutComposer() = runTest {
        // Дано: группа уже не в каталоге, история на телефоне осталась.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(GROUP_CHAT to listOf(message(id = "m10", sender = "m2"))),
        )
        groups.entry = null

        // Когда: чат открыт.
        val model = model().also { collect(it) }

        // Тогда: подпись, композер скрыт, писать нельзя, лента на месте.
        assertEquals(UiText.Res(R.string.groups_chat_left), model.uiState.value.header.subtitle)
        assertTrue(model.uiState.value.hidesComposer)
        assertFalse(model.uiState.value.canWrite)
        assertEquals(listOf("m10"), rig.messageIds(model))
        // Название неизвестно — «Группа», не «Контакт Inly» (C-0066).
        assertEquals(UiText.Res(R.string.groups_chat_untitled), model.uiState.value.header.name)
    }

    /** Группу удалили или меня удалили при открытом чате: шапка сохраняет её название (C-0066). */
    @Test
    fun removedGroupKeepsLastTitle() = runTest {
        // Дано: чат группы открыт, название известно.
        groups.entry = entry(GroupRole.OWNER)
        val model = model().also { collect(it) }

        // Когда: каталог убрал группу («Удалить группу» или меня удалили).
        groups.entry = null

        // Тогда: название на месте, подпись «Вы больше не участник».
        assertEquals(UiText.Raw(GROUP_TITLE), model.uiState.value.header.name)
        assertEquals(UiText.Res(R.string.groups_chat_left), model.uiState.value.header.subtitle)
    }

    /** Чат группы над фейками. */
    private fun model(): ChatViewModel = ChatViewModel(
        contactId = GROUP_CHAT,
        deps = ChatDependencies(
            communication = rig.communication,
            preferences = rig.preferences,
            avatars = FakeAvatarService(),
            chat = ChatServices(
                messages = rig.messages,
                preferences = rig.chatPrefs,
                preparer = rig.preparer,
                recorder = rig.recorder,
                player = rig.player,
                groups = groups,
            ),
        ),
        env = rig.environment(),
    )

    /** Подписка на состояние чата: без неё `stateIn` не собирает ленту. */
    private fun TestScope.collect(model: ChatViewModel): Job {
        // Сбор состояния до конца теста.
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        return job
    }

    /** Строка ленты сообщения [id]. */
    private fun row(model: ChatViewModel, id: String) =
        model.uiState.value.entries.filterIsInstance<ChatEntry.Message>().first { it.row.id == id }.row

    /** Сообщение группы: отправитель — участник [sender]; [name] — имя, которое он написал сам. */
    private fun message(id: String, sender: String?, name: String? = null, outgoing: Boolean = false) = ChatMessage(
        id = id,
        clientId = id,
        contactId = GROUP_CHAT,
        outgoing = outgoing,
        text = "Текст",
        createdAt = CREATED_AT,
        senderMemberId = sender,
        senderName = name,
    )

    /** Участник [id] с ролью [role]; [contactId] — моя строка контакта, если он мой контакт. */
    private fun member(id: String, role: GroupRole, contactId: String? = null, me: Boolean = false) =
        GroupMember(id, role, contactId = contactId, me = me, avatarVersion = null, devices = listOf(1))

    /** Группа «Семья»: m1 — я, m2 — мой контакт Боб, m3 и m4 — незнакомые. */
    private fun entry(role: GroupRole) = GroupEntry(
        group = Group(
            id = GROUP,
            title = GROUP_TITLE,
            photoVersion = null,
            myRole = role,
            myMemberId = "m1",
            joinApproval = false,
            muted = false,
            memberCount = MEMBERS,
            createdAt = CREATED_AT,
        ),
        members = listOf(
            member("m1", role, contactId = null, me = true),
            member("m2", GroupRole.MEMBER, contactId = "chat-2"),
            member("m3", GroupRole.MEMBER),
            member("m4", GroupRole.MEMBER),
        ),
    )

    /** Значения тестов и фейк групп. */
    companion object {
        /** id группы в протоколе. */
        const val GROUP = "g1"

        /** Ключ чата группы в истории. */
        const val GROUP_CHAT = "g:g1"

        /** Название группы. */
        const val GROUP_TITLE = "Семья"

        /** Участников по данным сервера. */
        const val MEMBERS = 3

        /** Время сообщений теста, секунды. */
        const val CREATED_AT = 1_700_000_000L
    }
}
