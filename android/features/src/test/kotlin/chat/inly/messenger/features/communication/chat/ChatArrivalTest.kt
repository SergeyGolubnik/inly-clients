/*
 * ChatArrivalTest.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: проверяет получателя, один вызов на двойное касание, сохранность ответа и подпись быстрой фразы.
 * Зачем: действие сразу отправляет сообщение, а подтверждение сервера ещё не означает доставку близким.
 * Связи: ChatRig, ChatArrival, ChatRowBuilder (C-0113).
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.communication.InlyMessageStatus
import chat.inly.messenger.features.communication.chat.ChatRig.Companion.CHAT
import chat.inly.messenger.features.communication.chat.ChatRig.Companion.OTHER
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.messages.MessageFailure
import chat.inly.messenger.services.messages.MessagesState
import chat.inly.messenger.services.testing.FakeAvatarService
import chat.inly.messenger.services.testing.FakeMessagesService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/** Быстрое сообщение из меню чата. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatArrivalTest {
    /** Фейки контактов, чатов и сообщений. */
    private val rig = ChatRig()

    /** Каталог текущих групп. */
    private val groups = FakeChatGroups()

    /** Группа с обычной ролью. */
    private val family = Group("family", "Family", null, GroupRole.MEMBER, "m1", false, false, 2, 1L)

    /** Главный диспетчер выполняет действия сразу. */
    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    /** Возвращаем диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Фраза не расходует текущий ответ и не подхватывает его текст. */
    @Test
    fun onlyOneStandaloneMessageToCurrentContact() = runTest {
        // Ответ ещё не закончен.
        rig.messages.mutableState.value = MessagesState(chats = mapOf(CHAT to listOf(rig.incoming("m", "Hi"))))
        // Шапка и черновик этого чата.
        val model = open(rig.model())
        model.composer.onReply(rig.row(model, "m"))
        model.composer.onTextChange("Draft")
        // Сохраняем состояние ответа до отправки.
        val before = model.uiState.value.composer
        assertEquals(CHAT, model.uiState.value.arrivalTarget)

        // Устаревший пункт от другого чата и лишнее нажатие игнорируются.
        model.arrival.send(OTHER, "Home")
        repeat(2) { model.arrival.send(CHAT, "Home") }
        assertEquals(listOf(FakeMessagesService.SentText(CHAT, "Home", null, false)), rig.messages.sentTexts)
        assertTrue("arrival:$CHAT" in rig.messages.calls)
        assertEquals(before, model.uiState.value.composer)
        model.onDisappear()
        assertEquals("Draft", rig.chatPrefs.prefs.value.drafts[CHAT])
    }

    /** Блокировка, удаление и уход с экрана исключают отправку через старое меню. */
    @Test
    fun noAccessToClosedOrBlockedChat() = runTest {
        // Каждый случай отдельно проверяет запрет в момент действия.
        val model = open(rig.model())
        rig.setContact(Contact(id = CHAT, blocked = true))
        assertNull(model.uiState.value.arrivalTarget)
        model.arrival.send(CHAT, "Home")
        rig.setContact(Contact(id = CHAT, deleted = true))
        assertNull(model.uiState.value.arrivalTarget)
        model.arrival.send(CHAT, "Home")
        rig.setContact(Contact(id = CHAT))
        model.onDisappear()
        model.arrival.send(CHAT, "Home")
        assertTrue(rig.messages.sentTexts.isEmpty())
    }

    /** Для группы проверяем активное членство и вид чата до отправки и при выборе фразы. */
    @Test
    fun activeGroupOnlyAndNoPromiseEveryoneRead() = runTest {
        // До вступления и в канале отправка недоступна.
        val key = family.chatKey
        val model = open(groupModel())
        assertNull(model.uiState.value.arrivalTarget)
        model.arrival.send(key, "Home")
        groups.entry = GroupEntry(family.copy(kind = GroupKind.CHANNEL), emptyList())
        assertNull(model.uiState.value.arrivalTarget)
        model.arrival.send(key, "Home")

        // Без других участников некому отправить сообщение.
        groups.entry = GroupEntry(family.copy(memberCount = 1), emptyList())
        assertNull(model.uiState.value.arrivalTarget)
        model.arrival.send(key, "Home")

        // В обычной группе «прочитано» может прийти до полной доставки.
        groups.entry = GroupEntry(family, emptyList())
        assertEquals(key, model.uiState.value.arrivalTarget)
        model.arrival.send(key, "Home")
        assertEquals(listOf(FakeMessagesService.SentText(key, "Home", null, false)), rig.messages.sentTexts)
        // Из группы пришли только отметки чтения.
        val message = rig.outgoing("a", "Home").copy(contactId = key, arrival = true, readAt = 1L)
        rig.messages.mutableState.value = MessagesState(chats = mapOf(key to listOf(message)))
        assertEquals(UiText.Res(R.string.chat_arrival_readGroup), rig.row(model, "a").footnote)
        model.onDisappear()
    }

    /** Квитанции не подменяем ответом сервера. Без сети видны часы и действие повтора. */
    @Test
    fun statusTracksQueueAndReceipts() = runTest {
        // Своё сообщение и обычная фраза с тем же текстом.
        val model = open(rig.model())
        val plain = rig.outgoing("m", "Home")
        val arrival = plain.copy(arrival = true)
        val offline = arrival.copy(delivery = MessageDelivery.FAILED, failureCode = MessageFailure.NETWORK.code)
        rig.messages.mutableState.value = MessagesState(chats = mapOf(CHAT to listOf(offline)))
        // Состояние при потере сети.
        val queued = rig.row(model, "m")
        assertEquals(InlyMessageStatus.SENDING, queued.status)
        assertEquals(UiText.Res(R.string.chat_arrival_waiting), queued.footnote)
        assertFalse(queued.footnoteIsError)
        assertTrue(queued.canRetry)
        model.menu.onRetry(queued)
        assertTrue("retry:m" in rig.messages.calls)

        // Отправка, сервер, доставка и чтение — разные этапы.
        val states = listOf(
            offline.copy(failureCode = MessageFailure.SERVER.code) to R.string.chat_failure_retry,
            arrival.copy(delivery = MessageDelivery.SENDING) to R.string.chat_status_sending,
            arrival to R.string.chat_status_sent,
            arrival.copy(deliveredAt = 1L) to R.string.chat_status_delivered,
            arrival.copy(deliveredAt = 1L, readAt = 2L) to R.string.chat_status_read,
        )
        for ((message, label) in states) {
            rig.messages.mutableState.value = MessagesState(chats = mapOf(CHAT to listOf(message)))
            assertEquals(UiText.Res(label), rig.row(model, "m").footnote)
        }
        rig.messages.mutableState.value = MessagesState(chats = mapOf(CHAT to listOf(plain)))
        assertNull(rig.row(model, "m").footnote)
        model.onDisappear()
    }

    /** Чат с подменяемым каталогом. */
    private fun groupModel() = ChatViewModel(
        family.chatKey,
        ChatDependencies(
            rig.communication,
            rig.preferences,
            FakeAvatarService(),
            ChatServices(rig.messages, rig.chatPrefs, rig.preparer, rig.recorder, rig.player, groups = groups),
        ),
        rig.environment(),
    )

    /** Состояние собирается, пока открыт экран. */
    private fun TestScope.open(model: ChatViewModel): ChatViewModel {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        model.onAppear()
        return model
    }
}
