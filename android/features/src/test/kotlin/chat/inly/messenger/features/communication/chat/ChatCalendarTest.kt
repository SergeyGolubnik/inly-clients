/*
 * ChatCalendarTest.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: проверяет состояние календаря на экране чата и предложение отправить события новичку.
 * Зачем: чужая группа, канал и утрата членства не должны открыть календарь.
 * Связи: ChatStateBuilder, ChatInputs, CalendarUi, GroupEntry.missingEvents.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.util.WallClock
import chat.inly.messenger.models.calendar.CalendarChange
import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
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
import java.time.ZoneId

/** Состояние календаря на экране чата. */
class ChatCalendarTest {
    /** Группа с обычной ролью участника. */
    private val group = Group("family", "Семья", null, GroupRole.MEMBER, "m1", false, false, 2, 1L)

    /** Событие за день до времени проверки его ещё ждёт. */
    private val dinner = CalendarChange.event("Ужин", NOW + 3600)

    /** Неотправленное событие. */
    private val row = ChatMessage(
        id = "c1",
        clientId = "c1",
        contactId = group.chatKey,
        outgoing = true,
        createdAt = 100,
        cal = dinner,
        delivery = MessageDelivery.FAILED,
    )

    /** Окружение с неподвижными часами. */
    private val env = ChatEnvironment(wallClock = WallClock { NOW }, zone = { ZoneId.of("UTC") })

    /** Открытый календарь. */
    private val source = ChatInputs(
        contacts = CommunicationState(),
        labels = CommunicationPrefs(),
        messages = MessagesState(chats = mapOf(group.chatKey to listOf(row))),
        chatPrefs = ChatPrefs(
            reminders = mapOf(
                CalendarReminder.key(group.chatKey, dinner.id) to CalendarReminder.HOUR,
                CalendarReminder.key("g:other", "x") to CalendarReminder.DAY,
            ),
        ),
        local = ChatLocal(calendarOpen = true),
        recording = VoiceRecordingState(),
        playback = VoicePlayback(),
        group = entry(joinedAt = 50),
    )

    /** Я и участник, вступивший в [joinedAt]. */
    private fun entry(joinedAt: Long) = GroupEntry(
        group,
        listOf(
            GroupMember("m1", GroupRole.MEMBER, null, true, null, listOf(1), joinedAt = 900),
            GroupMember("m2", GroupRole.OWNER, "c2", false, null, listOf(1), joinedAt = joinedAt),
        ),
    )

    /** Виден календарь этой группы, очередь и личный выбор, лента пуста. */
    @Test
    fun openCalendar() {
        // Экран этой группы.
        val builder = ChatStateBuilder(group.chatKey, env)
        assertNull(builder.build(source.copy(local = ChatLocal())).calendar)
        // Лист открыт.
        val state = builder.build(source)
        val ui = checkNotNull(state.calendar)
        assertEquals("Ужин", ui.calendar.events.single().title)
        assertEquals(listOf("c1"), ui.calendar.failedIds)
        assertEquals(mapOf(dinner.id to CalendarReminder.HOUR), ui.reminders)
        assertTrue(state.entries.isEmpty())
    }

    /** Предложение есть только при вступлении позже события, моё вступление не считается. */
    @Test
    fun shareForNewMember() {
        // Экран этой группы.
        val builder = ChatStateBuilder(group.chatKey, env)
        assertFalse(checkNotNull(builder.build(source).calendar).canShare)
        assertTrue(checkNotNull(builder.build(source.copy(group = entry(joinedAt = 200))).calendar).canShare)
    }

    /** Канал, чужая группа и потеря доступа закрывают лист. */
    @Test
    fun noAccessOutsideActiveGroup() {
        // Экран этой группы.
        val builder = ChatStateBuilder(group.chatKey, env)
        val channel = GroupEntry(group.copy(kind = GroupKind.CHANNEL), emptyList())
        assertNull(builder.build(source.copy(group = null)).calendar)
        assertNull(builder.build(source.copy(group = channel)).calendar)
        assertNull(ChatStateBuilder("g:other", env).build(source).calendar)
    }

    /** Неподвижное время. */
    private companion object {
        /** 24 декабря 2026, 16:00 UTC. */
        const val NOW = 1_798_128_000L
    }
}
