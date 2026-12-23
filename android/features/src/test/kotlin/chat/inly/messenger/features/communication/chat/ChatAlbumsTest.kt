/*
 * ChatAlbumsTest.kt
 * Inly Android · Features · Тесты
 *
 * Что делает: проверяет состояние альбомов на экране чата.
 * Зачем: альбом виден только в своей группе, а предложение новичку появляется вовремя (ADR-107).
 * Связи: ChatStateBuilder, AlbumsUi, GroupAlbums.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.models.albums.AlbumChange
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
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

/** Альбомы на экране чата. */
class ChatAlbumsTest {
    /** Группа с обычной ролью участника. */
    private val group = Group("family", "Семья", null, GroupRole.MEMBER, "m1", false, false, 2, 1L)

    /** Id фото в чате. */
    private val photoId = "73e06256-7eaa-494b-9a26-137a15cec480"

    /** Фото чата. */
    private val photo = ChatMessage(
        photoId,
        null,
        group.chatKey,
        false,
        createdAt = 100,
        attachment = ChatAttachment(AttachmentKind.IMAGE, "image/jpeg", size = 1, localFile = "a.jpg"),
    )

    /** Альбом с этим фото. */
    private val create = AlbumChange.create("Дача")

    /** Строки истории. */
    private val rows = listOf(create, create.copy(op = photoId, rev = 2, name = null, add = listOf(photoId)))
        .map { ChatMessage("r${it.rev}", null, group.chatKey, false, createdAt = 101, alb = it) }

    /** Открытые альбомы. */
    private val source = ChatInputs(
        contacts = CommunicationState(),
        labels = CommunicationPrefs(),
        messages = MessagesState(chats = mapOf(group.chatKey to rows + photo)),
        chatPrefs = ChatPrefs(),
        local = ChatLocal(albumsOpen = true),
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

    /** Виден альбом с фото; новичку предлагаем отправить только прежнее. */
    @Test
    fun openAlbums() {
        val builder = ChatStateBuilder(group.chatKey, ChatEnvironment())
        assertNull(builder.build(source.copy(local = ChatLocal())).albums)
        val ui = checkNotNull(builder.build(source).albums)
        assertEquals(listOf(photoId), ui.albums.albums.single().photos.map { it.messageId })
        assertEquals(listOf(photoId), ui.photos.map { it.id })
        assertFalse(ui.canShare)
        assertTrue(checkNotNull(builder.build(source.copy(group = entry(joinedAt = 200))).albums).canShare)
    }

    /** Канал, чужая группа и потеря доступа закрывают лист. */
    @Test
    fun noAccessOutsideActiveGroup() {
        val builder = ChatStateBuilder(group.chatKey, ChatEnvironment())
        val channel = GroupEntry(group.copy(kind = GroupKind.CHANNEL), emptyList())
        assertNull(builder.build(source.copy(group = null)).albums)
        assertNull(builder.build(source.copy(group = channel)).albums)
        assertNull(ChatStateBuilder("g:other", ChatEnvironment()).build(source).albums)
    }
}
