/*
 * ChannelServiceTest.kt
 * Inly Android · Services · Тесты · Каналы
 *
 * Что проверяет (C-0073, ADR-080, protocol/channels.md): шифр поста — AES-256-GCM с AAD `inly-ch1|group|ep|client_id`
 * (чужие группа/эпоха/пост не открываются); ключи эпох — первый побеждает, кривые мимо, перенос в пакете истории;
 * пост автора открывается у подписчика, у подписчика без ключа — «ждём ключ» и запрос, ключ пришёл — пост открылся;
 * устройство автора раздаёт все эпохи тем, кто просил, и снимает запросы; по `channel_rekey` заводит новую эпоху
 * и раздаёт её всем, эпоха сменилась под отправкой — один повтор с новым ключом.
 */

package chat.inly.messenger.services.channels

import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto
import chat.inly.messenger.services.devices.HistoryPackage
import chat.inly.messenger.services.e2e.AttachmentKey
import chat.inly.messenger.services.e2e.AttachmentKeys
import chat.inly.messenger.services.groups.GroupDirectory
import chat.inly.messenger.services.groups.GroupDto
import chat.inly.messenger.services.groups.GroupFailure
import chat.inly.messenger.services.groups.GroupInviteDto
import chat.inly.messenger.services.groups.GroupJoinDto
import chat.inly.messenger.services.groups.GroupJoinPreviewDto
import chat.inly.messenger.services.groups.GroupMemberDto
import chat.inly.messenger.services.groups.GroupReportDto
import chat.inly.messenger.services.groups.GroupRequestDto
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.groups.GroupViewDto
import chat.inly.messenger.services.groups.GroupsBackend
import chat.inly.messenger.services.messages.FakeAttachmentsBackend
import chat.inly.messenger.services.storage.SecureStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ChannelServiceTest {
    private class Memory : SecureStore {
        private val map = mutableMapOf<String, String>()

        override fun get(key: String): String? = map[key]

        override fun set(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
    }

    /** Сервер канала: посты, эпоха, запросы ключа — общий для всех устройств теста. */
    private class Server {
        var ep = 1
        var rekey = false
        var seq = 0L
        var staleOnce = false
        val posts = mutableListOf<ChannelPostDto>()
        val requests = mutableListOf<String>()
        val cleared = mutableListOf<String>()
        val epochs = mutableListOf<Int>()
    }

    /** [ChannelsBackend] устройства [me] поверх [server]. */
    private class Backend(val server: Server, val me: String) : ChannelsBackend {
        override suspend fun posts(groupId: String, after: Long, limit: Int) = BackendResult.Success(
            ChannelPostsDto(server.posts.filter { it.seq > after }.sortedBy { it.seq }.take(limit)),
        )

        override suspend fun create(groupId: String, body: ChannelPostCreateDto): BackendResult<ChannelPostDto> {
            if (server.staleOnce || body.ep != server.ep) {
                server.staleOnce = false
                return BackendResult.Failure(BackendError.Http(409, BackendErrorCode.CHANNEL_EPOCH_STALE, "stale"))
            }
            val post = ChannelPostDto(
                id = "p${server.posts.size + 1}",
                clientId = body.clientId,
                num = server.posts.size + 1L,
                seq = ++server.seq,
                authorMemberId = me,
                parentId = body.parentId,
                createdAt = server.seq,
                ep = body.ep,
                body = body.body,
            )
            server.posts += post
            return BackendResult.Success(post)
        }

        override suspend fun edit(groupId: String, postId: String, body: ChannelPostEditDto) = unused<ChannelPostDto>()
        override suspend fun delete(groupId: String, postId: String) = unused<ChannelPostDto>()
        override suspend fun react(groupId: String, postId: String, emoji: String?) = unused<ChannelPostDto>()
        override suspend fun pin(groupId: String, postId: String, pinned: Boolean) = unused<ChannelPostDto>()
        override suspend fun read(groupId: String, num: Long) = BackendResult.Success(Unit)

        override suspend fun epoch(groupId: String, ep: Int): BackendResult<Int> {
            server.epochs += ep
            if (ep != server.ep + 1) {
                return BackendResult.Failure(BackendError.Http(409, BackendErrorCode.CHANNEL_EPOCH_STALE, "x"))
            }
            server.ep = ep
            server.rekey = false
            return BackendResult.Success(ep)
        }

        override suspend fun requestKey(groupId: String): BackendResult<Unit> {
            if (me !in server.requests) server.requests += me
            return BackendResult.Success(Unit)
        }

        override suspend fun keyRequests(groupId: String) = BackendResult.Success(server.requests.toList())

        override suspend fun clearKeyRequests(groupId: String, memberIds: List<String>): BackendResult<Unit> {
            server.cleared += memberIds
            server.requests.removeAll(memberIds)
            return BackendResult.Success(Unit)
        }

        private fun <T> unused(): BackendResult<T> = BackendResult.Failure(BackendError.Network)
    }

    /** Каталог: канал глазами [me] (Аня — владелец, Боря — подписчик). */
    private class Groups(val server: Server, val me: String) : GroupsBackend {
        fun view() = GroupViewDto(
            group = GroupDto(
                id = GROUP,
                title = "Новости",
                myRole = roleOf(me),
                myMemberId = me,
                kind = "channel",
                channelEp = server.ep,
                channelRekey = server.rekey && roleOf(me) == "owner",
            ),
            members = listOf(ALICE, BOB).map { GroupMemberDto(it, roleOf(it), null, it == me, devices = listOf(1)) },
        )

        override suspend fun list() = BackendResult.Success(listOf(view().group))
        override suspend fun get(id: String) = BackendResult.Success(view())
        override suspend fun create(clientId: String, title: String, contactIds: List<String>) = unused<GroupDto>()
        override suspend fun update(
            id: String,
            title: String?,
            joinApproval: Boolean?,
            muted: Boolean?,
            disappearS: Int?,
        ) = unused<GroupDto>()
        override suspend fun delete(id: String) = unused<Unit>()
        override suspend fun setPhoto(id: String, jpeg: ByteArray?) = unused<Unit>()
        override suspend fun addMembers(id: String, contactIds: List<String>) = unused<Unit>()
        override suspend fun removeMember(id: String, memberId: String) = unused<Unit>()
        override suspend fun setRole(id: String, memberId: String, role: String) = unused<Unit>()
        override suspend fun invite(id: String, revoke: Boolean) = unused<GroupInviteDto?>()
        override suspend fun preview(code: String) = unused<GroupJoinPreviewDto>()
        override suspend fun join(code: String) = unused<GroupJoinDto>()
        override suspend fun requests(id: String) = unused<List<GroupRequestDto>>()
        override suspend fun decide(id: String, requestId: String, approve: Boolean) = unused<Unit>()
        override suspend fun report(id: String, messageId: String, reason: String, envelopes: List<EnvelopeOutDto>) =
            unused<Unit>()
        override suspend fun reports(id: String) = unused<List<GroupReportDto>>()
        override suspend fun resolve(id: String, reportId: String, action: String) = unused<Unit>()

        private fun <T> unused(): BackendResult<T> = BackendResult.Failure(BackendError.Network)
    }

    /** Устройство участника [me]: сервис, ключи и что оно разослало (канал → кому → эпохи). */
    private class Device(scope: TestScope, server: Server, me: String) {
        val keys = ChannelKeyChannel(Memory())
        val dir = GroupDirectory(Groups(server, me), null, null)
        val sent = mutableListOf<Pair<List<String>, Set<Int>>>()
        val service = ChannelService(
            backend = Backend(server, me),
            groups = dir,
            keys = keys,
            store = ChannelPostStore(null),
            attachmentKeys = null,
            myName = { me.take(5) },
            scope = scope.backgroundScope,
            newId = { "client-${counter++}" },
        )

        init {
            keys.sender = { _, k, members ->
                sent += members to k.keys
                true
            }
        }

        private companion object {
            var counter = 0
        }
    }

    @Test
    fun `шифр — туда и обратно, AAD привязывает группу, эпоху и пост`() {
        val key = ByteArray(32) { it.toByte() }
        val body = ChannelCipher.seal(key, GROUP, 1, "c1", "привет".toByteArray())
        assertEquals("привет", ChannelCipher.open(key, GROUP, 1, "c1", body)?.decodeToString())
        assertNull(ChannelCipher.open(key, "другая", 1, "c1", body))
        assertNull(ChannelCipher.open(key, GROUP, 2, "c1", body))
        assertNull(ChannelCipher.open(key, GROUP, 1, "c2", body))
        assertNull(ChannelCipher.open(ByteArray(32), GROUP, 1, "c1", body))
        assertNull(ChannelCipher.open(key, GROUP, 1, "c1", "кривое"))
    }

    @Test
    fun `шифр — образец для iOS (Node crypto — тот же результат)`() {
        val body = ChannelCipher.seal(ByteArray(32) { it.toByte() }, GROUP, 1, "c1", "hi".toByteArray(), ByteArray(12))
        assertEquals(VECTOR, body)
    }

    @Test
    fun `ключи эпох — первый побеждает, кривые мимо, пакет истории переносит`() {
        val store = ChannelKeyStore(Memory())
        assertTrue(store.put(GROUP, mapOf(1 to ByteArray(32) { 1 })))
        assertFalse(store.put(GROUP, mapOf(1 to ByteArray(32) { 9 }, 0 to ByteArray(32), 2 to ByteArray(5))))
        assertArrayEquals(ByteArray(32) { 1 }, store.key(GROUP, 1))
        assertEquals(setOf(1), store.keys(GROUP).keys)

        val file = File.createTempFile("channel-keys", ".pkg")
        try {
            HistoryPackage.write(file, emptyMap(), null, channelKeys = store.export())
            val read = mutableMapOf<String, Map<Int, String>>()
            file.inputStream().use { HistoryPackage.read(it, null, channelKeys = read) }
            val restored = ChannelKeyStore(Memory())
            restored.import(read)
            assertArrayEquals(ByteArray(32) { 1 }, restored.key(GROUP, 1))
            assertEquals(setOf(GROUP), restored.groups())
        } finally {
            file.delete()
        }
    }

    /** Даты для сортировки видны на обоих устройствах независимо от доступности ключа (ERR-0139). */
    @Test
    fun `для сортировки учитывается последний пост без ключа, но не комментарий или удалённый пост`() = runTest {
        // Аня публикует два поста, Боря видит время даже без ключа.
        val server = Server()
        val alice = Device(this, server, ALICE)
        val bob = Device(this, server, BOB)
        alice.dir.refresh()
        bob.dir.refresh()
        alice.keys.store.put(GROUP, mapOf(1 to ByteArray(32) { 7 }))
        alice.service.send(GROUP, "первый")
        alice.service.send(GROUP, "второй")
        alice.service.send(GROUP, "комментарий", parentId = "p2")
        bob.service.sync(GROUP)
        assertEquals(mapOf(GROUP to 2L), alice.service.lastPostTimes.first())
        assertEquals(mapOf(GROUP to 2L), bob.service.lastPostTimes.first())

        // Удаление возвращает предыдущую дату.
        server.posts += server.posts[1].copy(seq = ++server.seq, body = null, deletedAt = server.seq)
        bob.service.sync(GROUP)
        assertEquals(mapOf(GROUP to 1L), bob.service.lastPostTimes.first())
    }

    @Test
    fun `пост автора открывается у подписчика, без ключа — ждём и просим, ключ пришёл — открылся`() = runTest {
        val server = Server()
        val alice = Device(this, server, ALICE)
        val bob = Device(this, server, BOB)
        alice.dir.refresh()
        bob.dir.refresh()
        val k1 = ByteArray(32) { 7 }
        alice.keys.store.put(GROUP, mapOf(1 to k1))

        val posted = alice.service.send(GROUP, "первый пост")
        assertTrue(posted is GroupResult.Done)
        assertEquals("первый пост", (posted as GroupResult.Done).value.text)
        assertTrue(posted.value.mine)

        bob.service.sync(GROUP)
        val locked = bob.service.posts(GROUP).first().single()
        assertTrue(locked.locked)
        assertNull(locked.text)
        assertTrue(bob.service.waitingKey(GROUP).first())
        assertEquals(listOf(BOB), server.requests)
        // Подписчик без ключа писать не может.
        assertEquals(GroupResult.Failed(GroupFailure.NO_KEY), bob.service.send(GROUP, "нельзя"))

        // Автор раздаёт: все эпохи — тем, кто просил; запросы сняты.
        alice.service.serve(GROUP)
        assertEquals(listOf(listOf(BOB) to setOf(1)), alice.sent)
        assertEquals(listOf(BOB), server.cleared)
        bob.keys.receive(GROUP, mapOf(1 to k1))
        val opened = bob.service.posts(GROUP).first().single()
        assertFalse(opened.locked)
        assertEquals("первый пост", opened.text)
        assertEquals(ALICE.take(5), opened.authorName)
        assertFalse(opened.mine)
        assertFalse(bob.service.waitingKey(GROUP).first())
    }

    @Test
    fun `channel_rekey — новая эпоха всем, эпоха сменилась под отправкой — повтор новым ключом`() = runTest {
        val server = Server()
        val alice = Device(this, server, ALICE)
        alice.keys.store.put(GROUP, mapOf(1 to ByteArray(32) { 1 }))
        server.rekey = true
        alice.service.serve(GROUP)
        assertEquals(listOf(2), server.epochs)
        assertEquals(2, server.ep)
        assertTrue(alice.keys.store.has(GROUP, 2))
        assertEquals(listOf(listOf(ALICE, BOB) to setOf(1, 2)), alice.sent)

        server.staleOnce = true
        val posted = alice.service.send(GROUP, "после смены")
        assertTrue(posted is GroupResult.Done)
        assertEquals(2, server.posts.single().ep)
        val body = checkNotNull(server.posts.single().body)
        val plain = ChannelCipher.open(alice.keys.store.key(GROUP, 2)!!, GROUP, 2, server.posts.single().clientId, body)
        assertTrue(plain!!.decodeToString().contains("после смены"))
    }

    @Test
    fun `вложение поста — загрузка частями в группу, скачивание один раз в папку, без ключа — нет`() = runTest {
        val server = Server()
        val files = FakeAttachmentsBackend(partBytes = 4)
        val keys = AttachmentKeys(Memory())
        val dir = kotlin.io.path.createTempDirectory("channel-media").toFile()
        val service = ChannelService(
            backend = Backend(server, ALICE),
            groups = GroupDirectory(Groups(server, ALICE), null, null),
            keys = ChannelKeyChannel(Memory()),
            store = ChannelPostStore(null),
            attachmentKeys = keys,
            myName = { null },
            scope = backgroundScope,
            attachments = files,
            mediaDir = dir,
        )
        val photo = File.createTempFile("photo", ".jpg").apply { writeBytes(ByteArray(10) { it.toByte() }) }
        val sent = service.uploadAttachment(GROUP, photo, "image/jpeg")
        assertEquals(GroupResult.Done("slot-1"), sent)
        assertEquals("g:$GROUP", files.created.single().contactId)
        assertEquals(listOf(4, 4, 2), files.partSizes)

        val id = "abcdef01-0000"
        files.files[id] = byteArrayOf(1, 2, 3)
        assertNull(service.media(id))
        keys.put(AttachmentKey(id, "a2V5", "image/jpeg", null, 3, 4))
        val file = service.media(id)
        assertArrayEquals(byteArrayOf(1, 2, 3), file?.readBytes())
        files.files.remove(id)
        assertEquals(file, service.media(id))
        assertNull(service.media("../evil"))
    }

    private companion object {
        const val GROUP = "11111111-1111-1111-1111-111111111111"
        const val ALICE = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
        const val BOB = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"

        /** Ключ 00..1f, nonce — нули, AAD `inly-ch1|<GROUP>|1|c1`, текст «hi». */
        const val VECTOR = "AAAAAAAAAAAAAAAAZtWqD+t6nH6zPx3jI81OoAvb"

        fun roleOf(member: String) = if (member == ALICE) "owner" else "subscriber"
    }
}
