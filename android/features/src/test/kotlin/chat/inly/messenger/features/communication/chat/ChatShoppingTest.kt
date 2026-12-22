/*
 * ChatShoppingTest.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: проверяет список покупок отдельно от ленты и защищает границы группы.
 * Зачем: смена чата или потеря членства при открытом листе не должна оставить чужие покупки на экране.
 * Связи: ChatStateBuilder, ChatInputs, ShoppingList.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.models.messages.ShoppingChange
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.messages.ChatPrefs
import chat.inly.messenger.services.messages.MessagesState
import chat.inly.messenger.services.messages.voice.VoicePlayback
import chat.inly.messenger.services.messages.voice.VoiceRecordingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Состояние листа покупок на экране чата. */
class ChatShoppingTest {
    /** Группа с обычной ролью участника. */
    private val group = Group("family", "Семья", null, GroupRole.MEMBER, "m1", false, false, 2, 1L)

    /** Неотправленное изменение покупок. */
    private val first = ChatMessage(
        id = "s1",
        clientId = "s1",
        contactId = group.chatKey,
        outgoing = true,
        createdAt = 1L,
        shop = ShoppingChange.add("Хлеб"),
        delivery = MessageDelivery.FAILED,
    )

    /** Содержимое открытого листа при двух разных группах в истории. */
    private val source = ChatInputs(
        contacts = CommunicationState(),
        labels = CommunicationPrefs(),
        messages = MessagesState(
            chats = mapOf(
                group.chatKey to listOf(first),
                "g:other" to listOf(first.copy(id = "s2", contactId = "g:other", shop = ShoppingChange.add("Соль"))),
            ),
        ),
        chatPrefs = ChatPrefs(),
        local = ChatLocal(shoppingOpen = true),
        recording = VoiceRecordingState(),
        playback = VoicePlayback(),
        group = GroupEntry(group, emptyList()),
    )

    /** В списке только эта группа, очередь видна, а в ленте сообщения нет. */
    @Test
    fun onlyCurrentGroupInSheetAndNoChatBubbles() {
        // Закрытый лист не читает историю покупок.
        val builder = ChatStateBuilder(group.chatKey, ChatEnvironment())
        val closed = builder.build(source.copy(local = ChatLocal()))
        assertTrue(closed.canShop)
        assertNull(closed.shopping)
        // Открытый лист показывает покупку и повтор отправки.
        val state = builder.build(source)
        val shopping = checkNotNull(state.shopping)
        assertEquals(first.shop?.id, shopping.items.single().id)
        assertTrue(shopping.pending)
        assertEquals(listOf(first.id), shopping.failedIds)
        assertTrue(state.entries.isEmpty())
    }

    /** Полоса простого режима пользуется допусками чата и не открывает лист при входе. */
    @Test
    fun simpleModeOffersActionsOnlyForCurrentMembers() {
        // Группа без открытого листа.
        val builder = ChatStateBuilder(group.chatKey, ChatEnvironment())
        val simple = source.copy(local = ChatLocal(), chatPrefs = ChatPrefs(simpleMode = true))
        val active = builder.build(simple)
        assertFalse(builder.build(source).simpleMode)
        assertTrue(active.simpleMode)
        assertTrue(active.canShop)
        assertEquals(group.chatKey, active.arrivalTarget)
        assertNull(active.shopping)
        // После утраты членства исчезают оба действия.
        val left = builder.build(simple.copy(group = null))
        assertFalse(left.canShop)
        assertNull(left.arrivalTarget)
    }

    /** Канал, чужая группа, личный чат и потеря доступа скрывают и кнопку, и открытый лист. */
    @Test
    fun noAccessOutsideActiveGroup() {
        // На каждом из этих экранов состояние старого листа нужно игнорировать.
        val builder = ChatStateBuilder(group.chatKey, ChatEnvironment())
        val channel = GroupEntry(group.copy(kind = GroupKind.CHANNEL), emptyList())
        val states = listOf(
            builder.build(source.copy(group = null)),
            builder.build(source.copy(group = channel)),
            ChatStateBuilder("g:other", ChatEnvironment()).build(source),
            ChatStateBuilder("personal", ChatEnvironment()).build(source.copy(group = null)),
        )
        for (state in states) {
            assertFalse(state.canShop)
            assertNull(state.shopping)
        }
    }
}
