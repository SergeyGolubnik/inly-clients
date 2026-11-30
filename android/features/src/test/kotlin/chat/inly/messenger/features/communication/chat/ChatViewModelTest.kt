/*
 * ChatViewModelTest.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: проверяет ViewModel чата: шапка («печатает…», «в сети», «Говорит на …»), почему писать нельзя, лента,
 * закреп, черновик и открытый чат, отправка текста (поле очищается сразу, ответ, изменение, слишком длинный текст),
 * меню сообщения (перевод, повтор, закреп, копирование), что можно с чужим сообщением, пометка «Переслано», окна
 * (удалить, пожаловаться, переслать текст и вложение),
 * вложения (подготовка, лист «Отправить», «HD», отмена, касание), голосовые (разрешение, запись, отмена, короткая
 * запись, занят звук), поиск и подсветку перехода.
 * Зачем: чат — главный экран «Общения»; ошибки здесь — потерянный текст, неотправленное вложение, лишний платный
 * перевод
 * (ERR-0228, ERR-0229, ERR-0236, ERR-0237, ERR-0252 iOS).
 * Связи: ChatViewModel с фейками сервисов из общих тестовых фикстур.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.ChatRig.Companion.CHAT
import chat.inly.messenger.features.communication.chat.ChatRig.Companion.HIGHLIGHT_FADE_MILLIS
import chat.inly.messenger.features.communication.chat.ChatRig.Companion.OTHER
import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.chat.model.ChatRequest
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.messages.MessagesState
import chat.inly.messenger.services.messages.PeerPresence
import chat.inly.messenger.services.testing.FakeMessagesService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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

/** Тесты ViewModel чата. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {
    /** Чат под тестом над фейками. */
    private val rig = ChatRig()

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

    /** Шапка: имя по метке, «Говорит на», затем «в сети» и «печатает…» по каналу. */
    @Test
    fun headerFollowsPresenceAndTyping() = runTest {
        // Дано: чат открыт и состояние собирается.
        val model = rig.model().also { collect(it) }
        assertEquals(UiText.Raw("Аня"), model.uiState.value.header.name)
        assertNull(model.uiState.value.header.subtitle)

        // Когда: собеседник в сети.
        rig.messages.mutableState.value = MessagesState(presence = mapOf(CHAT to PeerPresence(online = true)))

        // Тогда: «в сети».
        assertEquals(UiText.Res(R.string.chat_header_online), model.uiState.value.header.subtitle)

        // Когда: он печатает.
        rig.messages.mutableState.value = MessagesState(
            typing = setOf(CHAT),
            presence = mapOf(CHAT to PeerPresence(true)),
        )

        // Тогда: «печатает…» важнее.
        assertEquals(UiText.Res(R.string.chat_header_typing), model.uiState.value.header.subtitle)
    }

    /** Заблокированному и удалившему данные писать нельзя; причина — своим текстом; звонить тоже нельзя. */
    @Test
    fun blockedAndDeletedCannotBeWritten() = runTest {
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }
        assertTrue(model.uiState.value.canWrite)

        // Когда: контакт заблокирован.
        rig.setContact(Contact(id = CHAT, blocked = true))

        // Тогда: писать и звонить нельзя, причина — «Вы заблокировали».
        assertFalse(model.uiState.value.canWrite)
        assertFalse(model.uiState.value.canCall)
        assertEquals(UiText.Res(R.string.chat_composer_blocked), model.uiState.value.writeBlocked)

        // Когда: контакт удалил данные.
        rig.setContact(Contact(id = CHAT, deleted = true))

        // Тогда: причина — «удалил данные».
        assertEquals(UiText.Res(R.string.chat_composer_peerDeleted), model.uiState.value.writeBlocked)
    }

    /** Сообщения выключены на сервере: писать нельзя, причины нет (остаётся «Позвонить»). */
    @Test
    fun messagesOffHidesComposer() = runTest {
        // Модель чата под тестом.
        val model = rig.model(env = rig.environment(messagesEnabled = false)).also { collect(it) }
        assertFalse(model.uiState.value.messagesEnabled)
        assertFalse(model.uiState.value.canWrite)
        assertNull(model.uiState.value.writeBlocked)
        assertEquals(UiText.Res(R.string.communication_chat_empty), model.uiState.value.emptyText)
    }

    /** Открытие: чат открыт для канала, непрочитанное отмечено, черновик восстановлен; уход сохраняет черновик. */
    @Test
    fun appearAndDisappearKeepDraftAndOpenChat() = runTest {
        // Дано: непрочитанное чужое сообщение и черновик.
        rig.messages.mutableState.value = MessagesState(chats = mapOf(CHAT to listOf(rig.incoming("m1", "Привет"))))
        rig.chatPrefs.setDraft(CHAT, "недописанное")
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Когда: экран появился.
        model.onAppear()

        // Тогда: чат открыт, «Новые сообщения» стоят перед m1, в поле черновик.
        assertEquals(CHAT, rig.messages.openChat)
        assertTrue(model.uiState.value.entries.any { it is ChatEntry.NewMessages })
        assertEquals("недописанное", model.uiState.value.composer.text)

        // Когда: текст изменён и экран ушёл.
        model.composer.onTextChange("продолжение")
        model.onDisappear()

        // Тогда: чат закрыт, черновик сохранён, плеер остановлен.
        assertNull(rig.messages.openChat)
        assertEquals("продолжение", rig.chatPrefs.prefs.value.drafts[CHAT])
        assertTrue(rig.player.calls.contains("stop"))
    }

    /** Отправка: поле очищается сразу, ответ уходит с цитатой, «печатает…» шлётся на набор. */
    @Test
    fun sendClearsFieldAndKeepsReply() = runTest {
        // Дано: чужое сообщение, на которое будет ответ.
        rig.messages.mutableState.value = MessagesState(chats = mapOf(CHAT to listOf(rig.incoming("m1", "Привет"))))
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }
        // Строка ленты.
        val row = rig.row(model, "m1")

        // Когда: ответ набран и отправлен.
        model.composer.onReply(row)
        model.composer.onTextChange("  Здравствуй  ")
        model.composer.onSend()

        // Тогда: ушёл обрезанный текст с ответом, поле и полоска очищены, собеседнику было «печатает…».
        assertEquals(listOf(FakeMessagesService.SentText(CHAT, "Здравствуй", "m1", false)), rig.messages.sentTexts)
        assertEquals("", model.uiState.value.composer.text)
        assertNull(model.uiState.value.composer.accessoryTitle)
        assertTrue(rig.messages.calls.contains("typed:$CHAT"))
    }

    /** Слишком длинный текст не уходит: уведомление «слишком длинное», текст остаётся в поле. */
    @Test
    fun tooLongTextIsNotSent() = runTest {
        // Модель чата под тестом.
        val model = rig.model(env = rig.environment(maxChars = 5)).also { collect(it) }
        model.composer.onTextChange("123456")

        model.composer.onSend()

        assertTrue(rig.messages.sentTexts.isEmpty())
        assertEquals(UiText.Res(R.string.chat_failure_tooLong), model.uiState.value.notice?.text)
        assertEquals("123456", model.uiState.value.composer.text)
    }

    /** Изменение: текст идёт в поле, полоска «Изменение», после отправки — правка, а не новое сообщение. */
    @Test
    fun editSendsEditNotNewMessage() = runTest {
        // Дано: своё отправленное сообщение.
        rig.messages.mutableState.value = MessagesState(chats = mapOf(CHAT to listOf(rig.outgoing("s1", "Привет"))))
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Когда: нажато «Изменить» и текст поправлен.
        model.composer.onEdit(rig.row(model, "s1"))
        assertEquals("Привет", model.uiState.value.composer.text)
        assertEquals(UiText.Res(R.string.chat_composer_editing), model.uiState.value.composer.accessoryTitle)
        model.composer.onTextChange("Привет!")
        model.composer.onSend()

        // Тогда: ушла правка, новых сообщений нет, полоска закрыта.
        assertTrue(rig.messages.calls.contains("edit:s1:Привет!"))
        assertTrue(rig.messages.sentTexts.isEmpty())
        assertNull(model.uiState.value.composer.accessoryTitle)
    }

    /** Отмена изменения возвращает пустое поле. */
    @Test
    fun cancelEditClearsField() = runTest {
        rig.messages.mutableState.value = MessagesState(chats = mapOf(CHAT to listOf(rig.outgoing("s1", "Привет"))))
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }
        model.composer.onEdit(rig.row(model, "s1"))

        model.composer.onCancelAccessory()

        assertEquals("", model.uiState.value.composer.text)
        assertNull(model.uiState.value.composer.accessoryTitle)
    }

    /** Меню: копирование — просьба к экрану, закреп и повтор уходят в сервис. */
    @Test
    fun menuActionsGoToService() = runTest {
        // Дано: чужое сообщение и своё неотправленное.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(
                CHAT to listOf(
                    rig.incoming("m1", "Hola"),
                    rig.outgoing("s1", "тест").copy(delivery = MessageDelivery.FAILED, failureCode = "network"),
                ),
            ),
        )
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Когда: копирование, закреп, повтор.
        model.menu.onCopy(rig.row(model, "m1"))
        assertEquals(ChatRequest.CopyText("Hola"), model.uiState.value.request)
        model.search.onRequestHandled()
        model.menu.onTogglePin(rig.row(model, "m1"))
        model.menu.onRetry(rig.row(model, "s1"))

        // Тогда: текст как есть; закреп и повтор в сервисе.
        assertEquals("Hola", (rig.row(model, "m1").text as UiText.Raw).value)
        assertTrue(rig.messages.calls.containsAll(listOf("pin:m1:true", "retry:s1")))
    }

    /** Удаление: вопрос хранит сообщение, «у всех» — только для своего; закрытие вопроса не теряет выбор до ответа. */
    @Test
    fun deleteAsksThenActs() = runTest {
        // Дано: своё и чужое сообщения.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(CHAT to listOf(rig.incoming("m1", "чужое"), rig.outgoing("s1", "своё"))),
        )
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Когда: удаление чужого.
        model.dialogs.onAskDelete(rig.row(model, "m1"))
        assertFalse(model.uiState.value.deleteTarget?.canForEveryone == true)
        model.dialogs.onDeleteForMe()

        // Тогда: удалено у себя, вопрос закрыт.
        assertTrue(rig.messages.calls.contains("deleteForMe:m1"))
        assertNull(model.uiState.value.deleteTarget)

        // Когда: удаление своего у всех.
        model.dialogs.onAskDelete(rig.row(model, "s1"))
        assertTrue(model.uiState.value.deleteTarget?.canForEveryone == true)
        model.dialogs.onDeleteForEveryone()

        // Тогда: удалено у всех.
        assertTrue(rig.messages.calls.contains("deleteForEveryone:s1"))
    }

    /** С3 (F05) · Чужое сообщение не правится и не удаляется у всех; своё — правится и удаляется у всех. */
    @Test
    fun `С3 чужое сообщение не правится и не удаляется у всех`() = runTest {
        // Дано: чужое и своё отправленные сообщения.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(CHAT to listOf(rig.incoming("m1", "чужое"), rig.outgoing("s1", "своё"))),
        )
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Тогда: у чужого пунктов «Изменить» и «Удалить у всех» нет, у своего они есть.
        val peer = rig.row(model, "m1")
        assertFalse(peer.canEdit)
        assertFalse(peer.canDeleteForEveryone)
        // Своё сообщение под тестом.
        val mine = rig.row(model, "s1")
        assertTrue(mine.canEdit)
        assertTrue(mine.canDeleteForEveryone)
    }

    /** С1 (F07) · Пересланное сообщение показывается с пометкой «Переслано»; обычное — без неё. */
    @Test
    fun `С1 пересланное сообщение помечено`() = runTest {
        // Дано: в ленте пересланное и обычное сообщения.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(
                CHAT to listOf(
                    rig.incoming("m1", "Привет").copy(forwarded = true),
                    rig.incoming("m2", "без пересылки"),
                ),
            ),
        )
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Тогда: пометка стоит только у пересланного.
        assertEquals(UiText.Res(R.string.chat_message_forwarded), rig.row(model, "m1").header)
        assertNull(rig.row(model, "m2").header)
    }

    /** Поиск: запрос сужает ленту, «Ничего не найдено»; касание найденного закрывает поиск и просит прокрутку. */
    @Test
    fun searchFiltersAndJumps() = runTest {
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(CHAT to listOf(rig.incoming("m1", "Встреча на вокзале"), rig.incoming("m2", "Привет"))),
        )
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Когда: поиск открыт и введён запрос.
        model.search.onOpen()
        model.search.onTextChange("вокзал")

        // Тогда: в ленте только найденное.
        assertEquals(listOf("m1"), rig.messageIds(model))
        model.search.onTextChange("нет такого")
        assertTrue(rig.messageIds(model).isEmpty())
        assertEquals(UiText.Res(R.string.chat_search_empty), model.uiState.value.emptyText)

        // Когда: найденное нажато.
        model.search.onTextChange("вокзал")
        model.search.onShowInChat(rig.row(model, "m1"))

        // Тогда: поиск закрыт, лента целая, просьба прокрутить к m1.
        assertFalse(model.uiState.value.isSearching)
        assertEquals(2, rig.messageIds(model).size)
        assertEquals(ChatEntry.messageEntryId("m1"), model.uiState.value.scrollRequest)
    }

    /** Переход из цитаты подсвечивает сообщение и гасит подсветку через полторы секунды. */
    @Test
    fun highlightFadesAfterJump() = runTest {
        rig.messages.mutableState.value = MessagesState(chats = mapOf(CHAT to listOf(rig.incoming("m1", "Привет"))))
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        model.search.onShowMessage("m1")
        assertTrue(rig.row(model, "m1").highlighted)
        model.search.onScrollHandled()
        advanceTimeBy(HIGHLIGHT_FADE_MILLIS)

        assertFalse(rig.row(model, "m1").highlighted)
        assertNull(model.uiState.value.scrollRequest)
    }

    /** Переход к цитате, которой нет в локальной истории: лента цела, подсветки нет. */
    @Test
    fun `С2 переход к отсутствующему оригиналу ничего не ломает`() = runTest {
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(CHAT to listOf(rig.incoming("m1", "Привет"), rig.incoming("m2", "Пока"))),
        )
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Когда: тап по цитате сообщения, которого уже нет.
        model.search.onShowMessage("нет-оригинала")

        // Тогда: просьба прокрутить записана, лента на месте, ни одна строка не подсвечена.
        assertEquals(ChatEntry.messageEntryId("нет-оригинала"), model.uiState.value.scrollRequest)
        assertEquals(listOf("m1", "m2"), rig.messageIds(model))
        // Строки ленты под тестом.
        val rows = model.uiState.value.entries.filterIsInstance<ChatEntry.Message>()
        assertTrue(rows.none { it.row.highlighted })

        // Когда: прокрутка исполнена.
        model.search.onScrollHandled()

        // Тогда: просьба снята, лента прежняя.
        assertNull(model.uiState.value.scrollRequest)
        assertEquals(listOf("m1", "m2"), rig.messageIds(model))
    }

    /** Закреплённое сообщение показывается плашкой с текстом и меткой «закреплено». */
    @Test
    fun pinnedBarShowsPinnedMessage() = runTest {
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(CHAT to listOf(rig.incoming("m1", "Встреча в 8"))),
        )
        rig.chatPrefs.setPinnedMessage(CHAT, "m1", pinned = true)
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        assertEquals(listOf(UiText.Raw("Встреча в 8")), model.uiState.value.pinned.map { it.text })
        assertTrue(rig.row(model, "m1").isPinned)
    }

    /** Закрепов несколько (C-0056): на плашке самые новые по ленте первыми, порядок закрепа не важен. */
    @Test
    fun severalPinsNewestFirst() = runTest {
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(
                CHAT to listOf(
                    rig.incoming("m1", "Первое"),
                    rig.incoming("m2", "Второе"),
                    rig.incoming("m3", "Третье"),
                ),
            ),
        )
        rig.chatPrefs.setPinnedMessage(CHAT, "m3", pinned = true)
        rig.chatPrefs.setPinnedMessage(CHAT, "m1", pinned = true)
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        assertEquals(listOf("m3", "m1"), model.uiState.value.pinned.map { it.id })
        assertTrue(rig.row(model, "m1").isPinned)
        assertTrue(!rig.row(model, "m2").isPinned)

        // «Открепить все» уходит в сервис сообщений.
        model.menu.onUnpinAll()
        assertTrue("unpinAll:$CHAT" in rig.messages.calls)
    }

    /** Контакт пропал из списка после загрузки — экран закрывается; до загрузки — нет. */
    @Test
    fun missingContactClosesScreenOnlyAfterLoad() = runTest {
        rig.communication.mutableState.value = CommunicationState()
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }
        assertTrue(model.uiState.value.isFound)

        rig.communication.mutableState.value = CommunicationState(
            contacts = listOf(Contact(id = OTHER)),
            isLoaded = true,
        )

        assertFalse(model.uiState.value.isFound)
    }

    /** Подписка на состояние, чтобы оно собиралось. */
    private fun TestScope.collect(model: ChatViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
    }

    /** Строки дел помощников. */
}
