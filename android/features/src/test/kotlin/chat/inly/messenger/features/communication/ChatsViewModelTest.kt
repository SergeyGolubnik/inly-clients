/*
 * ChatsViewModelTest.kt
 * Inly Android · Тесты · Общение
 *
 * Что делает: проверяет вкладку «Чаты»: порядок контактов (по последнему звонку, затем по давности), метка вместо
 * «Контакта Inly», подписи («Говорит…», «Заблокирован», «Удалил данные»), блокированные не в списке, фото из
 * сервиса, пустое состояние только после загрузки, значок «@» у группы с непрочитанным упоминанием меня (C-0052).
 * Зачем: список контактов — единственный вход в «Общение»; имена живут только на телефоне.
 * Связи: ChatsViewModel; фейки — FakeCommunicationService, FakeCommunicationPreferences, FakeAvatarService.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.FakeChatGroups
import chat.inly.messenger.features.communication.chats.ChatsViewModel
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.communication.CommunicationFailure
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.messages.MessagesState
import chat.inly.messenger.services.testing.FakeAttachmentPreparer
import chat.inly.messenger.services.testing.FakeAvatarService
import chat.inly.messenger.services.testing.FakeCallLauncher
import chat.inly.messenger.services.testing.FakeCallService
import chat.inly.messenger.services.testing.FakeChatPreferences
import chat.inly.messenger.services.testing.FakeCommunicationPreferences
import chat.inly.messenger.services.testing.FakeCommunicationService
import chat.inly.messenger.services.testing.FakeMessagesService
import chat.inly.messenger.services.testing.FakeVoicePlayer
import chat.inly.messenger.services.testing.FakeVoiceRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** Тесты ViewModel вкладки «Чаты». */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatsViewModelTest {
    /** Контакты и приглашения. */
    private val communication = FakeCommunicationService()

    /** Данные «Общения» на телефоне. */
    private val preferences = FakeCommunicationPreferences()

    /** Фото профилей. */
    private val avatars = FakeAvatarService()

    /** Сообщения чатов. */
    private val messages = FakeMessagesService()

    /** Закрепы и черновики чатов. */
    private val chatPrefs = FakeChatPreferences()

    /** Сервисы чата: сообщения и закрепы под тестом, остальное — заглушки. */
    private val chat = ChatServices(
        messages,
        chatPrefs,
        FakeAttachmentPreparer(),
        FakeVoiceRecorder(),
        FakeVoicePlayer(),
    )

    /** Главный диспетчер — диспетчер теста. */
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Порядок: недавний звонок выше, затем новее; заблокированные скрыты; метка вместо «Контакта Inly». */
    @Test
    fun rowsAreSortedLabeledAndWithoutBlocked() = runTest {
        // Дано: три контакта, один заблокирован, у одного есть метка и последний звонок.
        communication.mutableState.value = CommunicationState(
            contacts = listOf(
                Contact(id = "old", createdAt = 100L),
                Contact(id = "called", lastCallAt = 500L, createdAt = 50L),
                Contact(id = "blocked", createdAt = 900L, blocked = true),
                Contact(id = "new", createdAt = 300L),
            ),
            isLoaded = true,
        )
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, labels = mapOf("called" to "Мама Анна"))

        // Когда: вкладка собрана.
        val state = collect().uiState.value

        // Тогда: «called» первым (звонок 500 новее всего), затем «new» и «old»; заблокированного нет.
        assertEquals(listOf("called", "new", "old"), state.rows.map { it.id })
        assertEquals(UiText.Raw("Мама Анна"), state.rows.first().title)
        assertEquals("МА", state.rows.first().initials)
        assertEquals(UiText.Res(R.string.communication_contact_unnamed), state.rows[1].title)
    }

    /** Подписи: «Удалил данные», давно не заходил; у свежего контакта подписи нет. */
    @Test
    fun subtitlesFollowContactState() = runTest {
        // Дано: свежий контакт, удалившийся и давно не заходивший (часы теста — 100 суток после его захода).
        communication.mutableState.value = CommunicationState(
            contacts = listOf(
                Contact(id = "fresh", peerLastSeenAt = NOW, createdAt = 3L),
                Contact(id = "gone", deleted = true, createdAt = 2L),
                Contact(id = "stale", peerLastSeenAt = NOW - 100 * DAY, createdAt = 1L),
            ),
            isLoaded = true,
        )

        // Когда: вкладка собрана.
        val rows = collect().uiState.value.rows.associateBy { it.id }

        // Тогда: у каждой строки своя подпись.
        assertNull(rows.getValue("fresh").subtitle)
        assertEquals(UiText.Res(R.string.communication_contact_deleted), rows.getValue("gone").subtitle)
        assertEquals(UiText.Res(R.string.communication_contact_seenLongAgo), rows.getValue("stale").subtitle)
    }

    /** Пустое состояние — только после загрузки; отказ загрузки виден текстом. */
    @Test
    fun emptyOnlyAfterLoadAndFailureIsText() = runTest {
        // Дано: список ещё не загружен.
        val viewModel = collect()
        assertFalse(viewModel.uiState.value.isEmpty)

        // Когда: загружен пустым.
        communication.mutableState.value = CommunicationState(isLoaded = true)
        advanceUntilIdle()

        // Тогда: пусто.
        assertTrue(viewModel.uiState.value.isEmpty)

        // Когда: следующая загрузка не удалась из-за сети.
        communication.mutableState.value = CommunicationState(isLoaded = true, failure = CommunicationFailure.NETWORK)
        advanceUntilIdle()

        // Тогда: текст «Нет интернета».
        assertEquals(UiText.Res(R.string.common_error_noInternet), viewModel.uiState.value.failure)
    }

    /** Фото контакта подгружается и попадает в строку. */
    @Test
    fun photoIsAttachedToRow() = runTest {
        // Дано: у контакта фото.
        val photo = AvatarPhoto("c1:1", byteArrayOf(1, 2))
        avatars.contactPhotos["c1"] = photo
        communication.mutableState.value =
            CommunicationState(contacts = listOf(Contact(id = "c1", avatarVersion = 1)), isLoaded = true)

        // Когда: вкладка собрана.
        val state = collect().uiState.value

        // Тогда: фото в строке.
        assertEquals(photo, state.rows.single().photo)
        assertNull(state.failure)
    }

    /** «Вкладка появилась» просит сервис обновить контакты. */
    @Test
    fun appearRefreshesContacts() = runTest {
        // Когда: вкладка появилась.
        val viewModel = collect()
        viewModel.onAppear()
        advanceUntilIdle()

        // Тогда: загрузка запрошена.
        assertTrue("refresh" in communication.calls)
    }

    /** Строка показывает последнее сообщение, время и число непрочитанных. */
    @Test
    fun rowShowsLastMessageAndUnread() = runTest {
        // Дано: два чужих сообщения (одно прочитано) и своё последнее.
        communication.mutableState.value =
            CommunicationState(contacts = listOf(Contact(id = "c1")), isLoaded = true)
        messages.mutableState.value = MessagesState(
            chats = mapOf(
                "c1" to listOf(
                    message("a", outgoing = false, text = "Hola", at = NOW - 90).copy(readAt = NOW),
                    message("b", outgoing = false, text = "¿Qué tal?", at = NOW - 60),
                    message("c", outgoing = true, text = "Bien", at = NOW - 30),
                ),
            ),
        )

        // Когда: вкладка собрана.
        val row = collect().uiState.value.rows.single()

        // Тогда: «Вы: Bien», один непрочитанный и время.
        assertEquals(UiText.Res(R.string.chat_preview_you, UiText.Raw("Bien")), row.subtitle)
        assertEquals(1, row.unread)
        assertNotNull(row.time)
    }

    /** Закреп поднимает чат вверх; четвёртый закрепить нельзя — сообщение. */
    @Test
    fun pinnedChatsGoFirstAndLimitIsAnnounced() = runTest {
        // Дано: четыре контакта.
        communication.mutableState.value = CommunicationState(
            contacts = (1..4).map { Contact(id = "c$it", createdAt = it.toLong()) },
            isLoaded = true,
        )
        // ViewModel под проверкой.
        val viewModel = collect()

        // Когда: закреплены три чата, затем четвёртый.
        listOf("c1", "c2", "c3").forEach(viewModel::onTogglePin)
        viewModel.onTogglePin("c4")
        advanceUntilIdle()

        // Тогда: закреплённые идут первыми в порядке закрепа; о пределе сказано.
        assertEquals(listOf("c1", "c2", "c3", "c4"), viewModel.uiState.value.rows.map { it.id })
        assertEquals(listOf(true, true, true, false), viewModel.uiState.value.rows.map { it.isPinned })
        assertEquals(UiText.Res(R.string.chat_list_pinLimit, 3), viewModel.uiState.value.failure)
    }

    /** Архив уводит чат из основного списка в раздел «Архив», снимает закреп; повтор возвращает чат. */
    @Test
    fun archiveMovesChatOutOfListAndBack() = runTest {
        // Дано: два контакта, первый закреплён.
        communication.mutableState.value = CommunicationState(
            contacts = listOf(Contact(id = "a", createdAt = 1L), Contact(id = "b", createdAt = 2L)),
            isLoaded = true,
        )
        // ViewModel под проверкой.
        val viewModel = collect()
        viewModel.onTogglePin("a")

        // Когда: чат «a» убран в архив.
        viewModel.onToggleArchive("a")
        advanceUntilIdle()

        // Тогда: в списке только «b», в архиве «a» без закрепа, вкладка не пуста.
        assertEquals(listOf("b"), viewModel.uiState.value.rows.map { it.id })
        assertEquals(listOf("a"), viewModel.uiState.value.archived.map { it.id })
        assertFalse(viewModel.uiState.value.archived.single().isPinned)
        assertFalse(viewModel.uiState.value.isEmpty)

        // Когда: чат возвращён из архива.
        viewModel.onToggleArchive("a")
        advanceUntilIdle()

        // Тогда: оба в основном списке, архив пуст.
        assertEquals(setOf("a", "b"), viewModel.uiState.value.rows.map { it.id }.toSet())
        assertTrue(viewModel.uiState.value.archived.isEmpty())
    }

    /** «Без звука» уходит на сервер и виден в строке; отказ сервера — сообщение над списком. */
    @Test
    fun muteTogglesOnServerAndFailureIsAnnounced() = runTest {
        // Дано: один чат со звуком.
        communication.mutableState.value = CommunicationState(contacts = listOf(Contact(id = "c1")), isLoaded = true)
        // ViewModel под проверкой.
        val viewModel = collect()

        // Когда: чат переведён «Без звука».
        viewModel.onToggleMute("c1")
        advanceUntilIdle()

        // Тогда: запрос ушёл, строка помечена.
        assertTrue("setMuted c1 true" in communication.calls)
        assertTrue(viewModel.uiState.value.rows.single().isMuted)

        // Когда: сервер отказывает.
        communication.failure = CommunicationFailure.NETWORK
        viewModel.onToggleMute("c1")
        advanceUntilIdle()

        // Тогда: строка прежняя, над списком — сообщение.
        assertTrue(viewModel.uiState.value.rows.single().isMuted)
        assertEquals(UiText.Res(R.string.chat_list_failed), viewModel.uiState.value.failure)
    }

    /** Удаление: сначала вопрос с именем, «Отмена» ничего не стирает, «Удалить чат» — контакт и переписку. */
    @Test
    fun deleteAsksFirstThenErasesContactAndHistory() = runTest {
        // Дано: чат с меткой «Анна».
        communication.mutableState.value = CommunicationState(contacts = listOf(Contact(id = "c1")), isLoaded = true)
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, labels = mapOf("c1" to "Анна"))
        // ViewModel под проверкой.
        val viewModel = collect()

        // Когда: «Удалить», затем «Отмена».
        viewModel.onAskDelete("c1")
        advanceUntilIdle()
        assertEquals(UiText.Raw("Анна"), viewModel.uiState.value.deleteCandidate?.title)
        viewModel.onDeleteAnswered(confirmed = false)
        advanceUntilIdle()

        // Тогда: вопрос закрыт, ничего не удалено.
        assertNull(viewModel.uiState.value.deleteCandidate)
        assertTrue(communication.calls.none { it.startsWith("deleteContact") })

        // Когда: «Удалить», затем «Удалить чат».
        viewModel.onAskDelete("c1")
        advanceUntilIdle()
        viewModel.onDeleteAnswered(confirmed = true)
        advanceUntilIdle()

        // Тогда: контакт удалён на сервере, переписка очищена, строки нет.
        assertTrue("deleteContact c1" in communication.calls)
        assertTrue("clear:c1" in messages.calls)
        assertTrue(viewModel.uiState.value.rows.isEmpty())
    }

    /** Поиск: запрос находит сообщение всех чатов и фильтрует чаты по имени; архив при поиске не показывается. */
    @Test
    fun searchFindsMessagesAndFiltersChatsByName() = runTest {
        // Дано: два чата с метками, у первого есть переписка, второй убран в архив.
        communication.mutableState.value = CommunicationState(
            contacts = listOf(Contact(id = "c1"), Contact(id = "c2")),
            isLoaded = true,
        )
        preferences.mutablePrefs.value = CommunicationPrefs(
            isLoaded = true,
            labels = mapOf("c1" to "Анна", "c2" to "Борис"),
        )
        messages.mutableState.value = MessagesState(
            chats = mapOf("c1" to listOf(message("m1", outgoing = false, text = "Купить хлеб", at = NOW))),
        )
        // ViewModel под проверкой.
        val viewModel = collect()
        assertTrue(viewModel.uiState.value.showsSearch)

        // Когда: ищем слово из сообщения.
        viewModel.onSearchText("хлеб")
        advanceUntilIdle()

        // Тогда: сообщение найдено, чат по имени не совпал; приглашение «контактов нет» не показывается.
        assertEquals(listOf("m1"), viewModel.uiState.value.messageResults.map { it.id })
        assertEquals("хлеб", viewModel.uiState.value.searchText)
        assertTrue(viewModel.uiState.value.rows.isEmpty())
        assertFalse(viewModel.uiState.value.isEmpty)

        // Когда: запрос очищен, второй чат убран в архив.
        viewModel.onSearchText("")
        viewModel.onToggleArchive("c2")
        advanceUntilIdle()
        assertEquals(listOf("c2"), viewModel.uiState.value.archived.map { it.id })

        // Когда: ищем по имени первого чата.
        viewModel.onSearchText("анн")
        advanceUntilIdle()

        // Тогда: найден чат «Анна», сообщения не ищутся, архивный раздел при поиске скрыт.
        assertEquals(listOf("c1"), viewModel.uiState.value.rows.map { it.id })
        assertTrue(viewModel.uiState.value.messageResults.isEmpty())
        assertTrue(viewModel.uiState.value.archived.isEmpty())
    }

    /** Непрочитанное упоминание меня в группе даёт строке значок «@»; прочитанное — нет (C-0052). */
    @Test
    fun groupRowShowsMentionOfMe() = runTest {
        // Дано: группа «Семья», где меня упомянули, — сообщение прочитано.
        val groups = FakeChatGroups()
        groups.entry = groupEntry()
        messages.mutableState.value = MessagesState(
            chats = mapOf(GROUP_CHAT to listOf(groupMessage("g09").copy(readAt = NOW))),
        )
        // ViewModel под проверкой: вкладка с группами.
        val viewModel = groupModel(groups)

        // Когда: прочитанное сообщение с упоминанием.
        advanceUntilIdle()

        // Тогда: значка нет — упоминание прочитано.
        assertFalse(viewModel.uiState.value.rows.single { it.id == GROUP_CHAT }.hasMention)

        // Когда: пришло непрочитанное сообщение с упоминанием меня.
        messages.mutableState.value = MessagesState(
            chats = mapOf(GROUP_CHAT to listOf(groupMessage("g09").copy(readAt = NOW), groupMessage("g10"))),
        )
        advanceUntilIdle()

        // Тогда: у строки группы значок «@».
        assertTrue(viewModel.uiState.value.rows.single { it.id == GROUP_CHAT }.hasMention)
    }

    /** Отложенное сообщение не становится последним: подпись и порядок — по отправленному (C-0069). */
    @Test
    fun scheduledMessageIsNotLast() = runTest {
        // Дано: у «c1» отправленное раньше, у «c2» — отправленное давно и своё отложенное сейчас.
        communication.mutableState.value = CommunicationState(
            contacts = listOf(Contact(id = "c1", createdAt = 1L), Contact(id = "c2", createdAt = 1L)),
            isLoaded = true,
        )
        messages.mutableState.value = MessagesState(
            chats = mapOf(
                "c1" to listOf(message("c1a", outgoing = false, text = "Старое", at = NOW - DAY, chat = "c1")),
                "c2" to listOf(
                    message("c2a", outgoing = false, text = "Давнее", at = NOW - DAY * 2, chat = "c2"),
                    message("c2b", outgoing = true, text = "Позже", at = NOW, chat = "c2").copy(deliverAt = NOW + DAY),
                ),
            ),
        )

        // Когда: вкладка собрана.
        val state = collect().uiState.value

        // Тогда: «c1» выше (его сообщение свежее), а подпись «c2» — от отправленного, не от отложенного.
        assertEquals(listOf("c1", "c2"), state.rows.map { it.id })
        assertEquals(UiText.Raw("Давнее"), state.rows.single { it.id == "c2" }.subtitle)
    }

    /** Группа «Семья»: я m1, m2 — второй участник. */
    private fun groupEntry() = GroupEntry(
        group = Group(
            id = GROUP,
            title = "Семья",
            photoVersion = null,
            myRole = GroupRole.MEMBER,
            myMemberId = ME,
            joinApproval = false,
            muted = false,
            memberCount = 2,
            createdAt = 1L,
        ),
        members = emptyList(),
    )

    /** Сообщение группы с упоминанием меня: «Привет @Аня», отрезок с седьмого знака. */
    private fun groupMessage(id: String) = ChatMessage(
        id = id,
        clientId = null,
        contactId = GROUP_CHAT,
        outgoing = false,
        text = "Привет @Аня",
        createdAt = NOW,
        senderMemberId = "m2",
        mentions = listOf(ChatMention(ME, MENTION_AT, MENTION_LENGTH)),
    )

    /** ViewModel вкладки с группами: подписка на состояние до конца теста. */
    private fun TestScope.groupModel(groups: FakeChatGroups): ChatsViewModel {
        // ViewModel под проверкой; часы и язык заданы тестом.
        val viewModel = ChatsViewModel(
            callLauncher = FakeCallLauncher(),
            personalCall = FakeCallService().state,
            communication = communication,
            preferences = preferences,
            avatars = avatars,
            chat = chat,
            groups = groups,
            wallClock = { NOW },
            locale = { Locale.ENGLISH },
        )
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        return viewModel
    }

    /** Сообщение чата [chat]: [outgoing] — своё, [at] — секунды Unix. */
    private fun message(id: String, outgoing: Boolean, text: String, at: Long, chat: String = "c1") =
        ChatMessage(id = id, clientId = null, contactId = chat, outgoing = outgoing, text = text, createdAt = at)

    /** ViewModel с подпиской на состояние: поток живёт, пока идёт тест. */
    private fun TestScope.collect(): ChatsViewModel {
        // ViewModel под проверкой; часы и язык заданы тестом.
        val viewModel = ChatsViewModel(
            callLauncher = FakeCallLauncher(),
            personalCall = FakeCallService().state,
            communication = communication,
            preferences = preferences,
            avatars = avatars,
            chat = chat,
            wallClock = { NOW },
            locale = { Locale.ENGLISH },
        )
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        advanceUntilIdle()
        return viewModel
    }

    /** Значения тестов. */
    private companion object {
        /** «Сейчас» теста, секунды Unix. */
        const val NOW = 1_790_000_000L

        /** Сутки, секунды. */
        const val DAY = 86_400L

        /** id группы в протоколе. */
        const val GROUP = "g1"

        /** Ключ чата группы в истории. */
        const val GROUP_CHAT = "g:g1"

        /** Мой `member_id` в группе. */
        const val ME = "m1"

        /** С какого знака начинается «@Имя» в тексте «Привет @…». */
        const val MENTION_AT = 7

        /** Длина отрезка «@Аня», знаки. */
        const val MENTION_LENGTH = 4
    }
}
