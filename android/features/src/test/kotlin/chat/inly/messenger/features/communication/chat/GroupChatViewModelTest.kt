/*
 * GroupChatViewModelTest.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: проверяет чат группы (ключ `g:<id>`): шапка — название и число участников вместо «в сети» и звонков, но
 * с кнопками звонка в группе (C-0071) и плашкой «Идёт звонок» только когда я не в этом звонке; имя
 * отправителя над сообщением (метка контакта, его имя из содержимого, «Участник») и только у первого подряд,
 * «Удалить у всех» чужого — только админу, «Пожаловаться» зовёт report с причиной, удалённая группа остаётся
 * историей без композера, «@» показывает участников и отправляет упоминание (C-0052).
 * Зачем: C-0051 Ф3б, таблица «Права» `protocol/groups.md` и ADR-071: ошибка в правах отдаёт управление группой не
 * тому, а неверное имя отправителя путает людей в переписке.
 * Связи: ChatViewModel; фейк групп — FakeChatGroups (свой файл), сообщения и контакты — ChatRig (фейки :services).
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.groupcall.FakeGroupCalls
import chat.inly.messenger.models.call.CallJournalEntry
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.call.CallJournal
import chat.inly.messenger.services.call.NoCallJournal
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.groupcall.GroupCallInfo
import chat.inly.messenger.services.groupcall.GroupCallState
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.messages.MessagesState
import chat.inly.messenger.services.testing.FakeAvatarService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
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

    /** Групповые звонки: идущий звонок и мой звонок для плашки (C-0071). */
    private val calls = FakeGroupCalls()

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

    /** В группе шапка — название и число участников, звонков 1:1 нет, но есть звонок в группе; писать можно. */
    @Test
    fun groupHeaderShowsMembersWithoutCalls() = runTest {
        // Дано: я участник группы из трёх человек.
        groups.entry = entry(GroupRole.MEMBER)

        // Когда: чат группы открыт.
        val model = model().also { collect(it) }
        val state = model.uiState.value

        // Тогда: название, «3 участника», звонка 1:1 нет, звонок в группе есть, композер на месте.
        assertEquals(UiText.Raw(GROUP_TITLE), state.header.name)
        assertEquals(UiText.Plural(R.plurals.groups_memberCount, MEMBERS), state.header.subtitle)
        assertFalse(state.canCall)
        assertTrue(state.canGroupCall)
        assertTrue(state.canWrite)
        assertFalse(state.hidesComposer)
    }

    /** Идущий звонок группы — плашка «Идёт звонок · N» с «Войти» (C-0071). */
    @Test
    fun groupCallBannerShowsOngoingCall() = runTest {
        // Дано: в группе идёт звонок, я не в нём.
        groups.entry = entry(GroupRole.MEMBER)
        calls.mutableActive.value = mapOf(GROUP to callInfo(participants = listOf("m2", "m3"), video = true))

        // Когда: чат открыт.
        val model = model().also { collect(it) }

        // Тогда: плашка — звонок, двое в нём, видео.
        assertEquals(
            ChatUiState.GroupCallBanner(callId = CALL, count = 2, video = true),
            model.uiState.value.groupCallBanner,
        )
    }

    /** Одобрение в открытой истории даёт ровно одну сверку комнаты без автоматического входа. */
    @Test
    fun approvalRefreshesRoomOnlyWhileChatIsOpen() = runTest {
        // Пока моя заявка на рассмотрении, доступна только история.
        val model = model().also { collect(it) }
        model.onAppear()
        assertTrue(calls.calls.isEmpty())
        assertNull(model.uiState.value.groupCallBanner)

        // Состав звонка не менялся, поэтому кадра group_call нет.
        groups.entry = entry(GroupRole.MEMBER)
        assertEquals(listOf("refreshActive $GROUP"), calls.calls)
        calls.mutableActive.value = mapOf(GROUP to callInfo(listOf("m2", "m3")))
        assertEquals(2, model.uiState.value.groupCallBanner?.count)
        groups.entry = entry(GroupRole.ADMIN)
        assertEquals(1, calls.calls.size)

        // Повторная потеря и восстановление доступа, затем уход с экрана.
        groups.entry = null
        assertNull(model.uiState.value.groupCallBanner)
        groups.entry = entry(GroupRole.MEMBER)
        assertEquals(2, calls.calls.size)
        model.onDisappear()
        groups.entry = null
        groups.entry = entry(GroupRole.MEMBER)
        assertEquals(2, calls.calls.size)
    }

    /** Удаление группы: кадра конца нет, история доступна, вход и оба вида звонка недоступны. */
    @Test
    fun deletedGroupKeepsCallHistoryAndIgnoresLateParticipants() = runTest {
        groups.entry = entry(GroupRole.MEMBER)
        // На момент удаления комнаты в журнале уже есть запись после тайм-аута ОС.
        val journal = object : CallJournal by NoCallJournal {
            override val entries = MutableStateFlow(listOf(CallJournalEntry(CALL, GROUP_CHAT, false, CREATED_AT, null)))
        }
        calls.mutableActive.value = mapOf(GROUP to callInfo(listOf("m2")))
        // До исключения плашка видна.
        val model = model(journal).also { collect(it) }
        assertEquals(CALL, model.uiState.value.groupCallBanner?.callId)
        groups.entry = null
        assertNull(model.uiState.value.groupCallBanner)
        calls.mutableActive.value = mapOf(GROUP to callInfo(listOf("m2", "m3")))
        // Запоздалый кадр не отменяет потерю доступа.
        val state = model.uiState.value
        assertFalse(state.canGroupCall)
        assertNull(state.groupCallBanner)
        assertEquals("call-$CALL", state.entries.filterIsInstance<ChatEntry.Call>().single().id)
    }

    /** Исключение во время разговора: после выхода плашка из старого снимка не появляется. */
    @Test
    fun removedWhileInCallDoesNotOfferRejoinOnLeave() = runTest {
        groups.entry = entry(GroupRole.MEMBER)
        // Я в комнате со вторым участником.
        val room = callInfo(listOf("m1", "m2"))
        calls.mutableActive.value = mapOf(GROUP to room)
        calls.mutableState.value = GroupCallState(GroupCallState.Phase.LIVE, room)
        // Разговор идёт, пока чат остаётся открытым.
        val model = model().also { collect(it) }
        assertTrue(model.uiState.value.canGroupCall)
        groups.entry = null
        calls.mutableState.value = GroupCallState(GroupCallState.Phase.ENDED, room)
        assertFalse(model.uiState.value.canGroupCall)
        assertNull(model.uiState.value.groupCallBanner)
        assertNull(model().also { collect(it) }.uiState.value.groupCallBanner)
    }

    /** Истечение звонка ОС не добавляет строку активной комнаты, даже если баннер скрыт после входа. */
    @Test
    fun timedOutCallOnlyAppearsAfterRoomEnds() = runTest {
        groups.entry = entry(GroupRole.MEMBER)
        // Не смешивать прошлый пропущенный с текущим звонком.
        val missed = CallJournalEntry(CALL, GROUP_CHAT, false, CREATED_AT, null)
        // Журнал обновляется независимо от состояния комнаты.
        val journal = object : CallJournal by NoCallJournal {
            override val entries = MutableStateFlow(listOf(missed.copy(id = "old")))
        }
        // Текущая комната.
        val room = callInfo(participants = listOf("m2"))
        calls.mutableActive.value = mapOf(GROUP to room)
        // Чат открыт до тайм-аута.
        val model = model(journal).also { collect(it) }
        fun rows() = model.uiState.value.entries.filterIsInstance<ChatEntry.Call>()
        journal.entries.value += missed
        assertEquals("call-old", rows().single().id)
        calls.mutableState.value = GroupCallState(GroupCallState.Phase.LIVE, room)
        assertNull(model.uiState.value.groupCallBanner)
        assertEquals("call-old", rows().single().id)
        calls.mutableState.value = GroupCallState()
        calls.mutableActive.value = emptyMap()
        assertEquals(setOf("call-old", "call-$CALL"), rows().map { it.id }.toSet())
    }

    /** Я сам в этом звонке — плашки нет: входить некуда. */
    @Test
    fun groupCallBannerHiddenWhenImInTheCall() = runTest {
        // Дано: тот же звонок идёт, я в комнате.
        groups.entry = entry(GroupRole.MEMBER)
        calls.mutableActive.value = mapOf(GROUP to callInfo(participants = listOf("m1", "m2")))
        calls.mutableState.value = GroupCallState(
            phase = GroupCallState.Phase.LIVE,
            call = callInfo(participants = listOf("m1", "m2")),
            identity = "m1:1",
        )

        // Когда: чат открыт.
        val model = model().also { collect(it) }

        // Тогда: плашки нет.
        assertNull(model.uiState.value.groupCallBanner)
    }

    /** Личный чат: звонка в группе нет ни в шапке, ни плашкой, даже если в сборке звонки есть. */
    @Test
    fun personalChatHasNoGroupCall() = runTest {
        // Дано: звонок идёт в группе, но открыт личный чат.
        calls.mutableActive.value = mapOf(GROUP to callInfo(participants = listOf("m2")))

        // Когда: чат с контактом открыт.
        val model = model(chatId = ChatRig.CHAT).also { collect(it) }

        // Тогда: кнопок звонка в группе и плашки нет.
        assertFalse(model.uiState.value.canGroupCall)
        assertNull(model.uiState.value.groupCallBanner)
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
        // Модель чата под тестом.
        val model = model().also { collect(it) }

        // Когда: каталог убрал группу («Удалить группу» или меня удалили).
        groups.entry = null

        // Тогда: название на месте, подпись «Вы больше не участник».
        assertEquals(UiText.Raw(GROUP_TITLE), model.uiState.value.header.name)
        assertEquals(UiText.Res(R.string.groups_chat_left), model.uiState.value.header.subtitle)
    }

    /** «@» в группе показывает участников по началу имени: мой контакт есть, меня самого нет (C-0052). */
    @Test
    fun typingAtShowsMembersButMe() = runTest {
        // Дано: мой контакт «Боря» — участник группы.
        groups.entry = entry(GroupRole.MEMBER)
        rig.preferences.mutablePrefs.value =
            CommunicationPrefs(isLoaded = true, labels = mapOf(ChatRig.CHAT to "Аня", ChatRig.OTHER to "Боря"))
        // Модель чата под тестом.
        val model = model().also { collect(it) }

        // Когда: в поле набрано «Привет @Бо».
        model.composer.onTextChange("Привет @Бо")

        // Тогда: подсказка — мой контакт, меня в списке нет.
        assertEquals(listOf(ChatUiState.MentionSuggestion("m2", "Боря")), model.uiState.value.composer.mentions)
    }

    /** Выбор подсказки вставляет «@Имя », а отправка шлёт упоминание с отрезком в тексте (C-0052). */
    @Test
    fun pickedMentionGoesWithMessage() = runTest {
        // Дано: мой контакт «Боря» — участник группы.
        groups.entry = entry(GroupRole.MEMBER)
        rig.preferences.mutablePrefs.value =
            CommunicationPrefs(isLoaded = true, labels = mapOf(ChatRig.CHAT to "Аня", ChatRig.OTHER to "Боря"))
        // Модель чата под тестом.
        val model = model().also { collect(it) }

        // Когда: набрано «Привет @Бо» и выбран участник из подсказок.
        model.composer.onTextChange("Привет @Бо")
        model.composer.onMentionPicked(model.uiState.value.composer.mentions.single())

        // Тогда: в поле «Привет @Боря », подсказки скрыты.
        assertEquals("Привет @Боря ", model.uiState.value.composer.text)
        assertTrue(model.uiState.value.composer.mentions.isEmpty())

        // Когда: текст отправлен.
        model.composer.onSend()

        // Тогда: ушло упоминание m2 — отрезок «@Боря» с седьмого знака.
        val sent = rig.messages.sentTexts.single()
        assertEquals("Привет @Боря", sent.text)
        assertEquals(listOf(ChatMention("m2", AT, BORIS_LENGTH)), sent.mentions)
    }

    /** В личном чате «@» подсказок не даёт: упоминания только в группе (C-0052). */
    @Test
    fun personalChatHasNoMentionSuggestions() = runTest {
        // Модель личного чата под тестом.
        val model = rig.model().also { collect(it) }

        // Когда: в поле набрано «Привет @Бо».
        model.composer.onTextChange("Привет @Бо")

        // Тогда: подсказок нет и упоминание не уходит.
        assertTrue(model.uiState.value.composer.mentions.isEmpty())
        model.composer.onSend()
        assertTrue(rig.messages.sentTexts.single().mentions.isEmpty())
    }

    /** Строка ленты с упоминанием меня помечена: отрезок в строке и `mentionsMe` (C-0052). */
    @Test
    fun rowTellsWhenMentioned() = runTest {
        // Дано: сообщение участника с упоминанием меня в тексте.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(
                GROUP_CHAT to listOf(
                    message(id = "m10", sender = "m2").copy(
                        text = "Привет @Аня",
                        mentions = listOf(ChatMention("m1", AT, ANYA_LENGTH)),
                    ),
                ),
            ),
        )
        groups.entry = entry(GroupRole.MEMBER)

        // Когда: лента собрана.
        val model = model().also { collect(it) }

        // Тогда: упоминание в строке, и это я.
        assertEquals(listOf(ChatMention("m1", AT, ANYA_LENGTH)), row(model, "m10").mentions)
        assertTrue(row(model, "m10").mentionsMe)
    }

    /** Чат над фейками: группа или личный диалог с теми же сервисами. */
    private fun model(journal: CallJournal = NoCallJournal, chatId: String = GROUP_CHAT): ChatViewModel = ChatViewModel(
        contactId = chatId,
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
                calls = journal,
            ),
            groupCalls = calls,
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
}

/** id группы в протоколе. */
private const val GROUP = "g1"

/** id идущего звонка группы. */
private const val CALL = "c-1"

/** Ключ чата группы в истории. */
private const val GROUP_CHAT = "g:g1"

/** Название группы. */
private const val GROUP_TITLE = "Семья"

/** Участников по данным сервера. */
private const val MEMBERS = 3

/** Время сообщений теста, секунды. */
private const val CREATED_AT = 1_700_000_000L

/** С какого знака начинается «@Имя» в тексте «Привет @…». */
private const val AT = 7

/** Длина отрезка «@Аня», знаки. */
private const val ANYA_LENGTH = 4

/** Длина отрезка «@Боря», знаки. */
private const val BORIS_LENGTH = 5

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

/** Идущий звонок группы [GROUP]: участники — `member_id`s из сервера. */
private fun callInfo(participants: List<String>, video: Boolean = false) = GroupCallInfo(
    id = CALL,
    groupId = GROUP,
    video = video,
    startedBy = "m2",
    startedAt = CREATED_AT,
    ended = false,
    participants = participants,
)
