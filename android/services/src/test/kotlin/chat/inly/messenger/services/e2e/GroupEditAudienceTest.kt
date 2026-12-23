/*
 * GroupEditAudienceTest.kt
 * Inly Android · Services · Тесты · Группы
 *
 * Что проверяет (ERR-0372, ADR-109): кого повтор правки пропускает по ответу `devices_mismatch`; разбор ответа сервера
 * и весь путь правки с шифрованием на фейках.
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.DevicesMismatch
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.ErrorDto
import chat.inly.messenger.services.groups.GroupDirectory
import chat.inly.messenger.services.groups.GroupDto
import chat.inly.messenger.services.groups.GroupMemberDto
import chat.inly.messenger.services.groups.GroupViewDto
import chat.inly.messenger.services.messages.FakeMessagesBackend
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Проверки состава правки. */
class GroupEditAudienceTest {
    @Test
    fun `новичок пропускается, сменивший устройство и частично лишний остаются`() {
        val answer = """{"code":"devices_mismatch","error":"x",
            "missing":[{"to":"member","member_id":"bob","device_no":2}],
            "extra":[{"to":"member","member_id":"VERA","device_no":1},{"to":"member","member_id":"bob","device_no":1},
            {"to":"member","member_id":"gleb","device_no":2},{"to":"self","device_no":3}]}"""
        val mismatch = BackendJson.format.decodeFromString(ErrorDto.serializer(), answer).mismatch()
        val sent = mapOf("vera" to setOf(1), "bob" to setOf(1), "gleb" to setOf(1, 2), "dina" to setOf(1))
        assertEquals(setOf("vera"), mismatch?.outsiders(sent))
        assertEquals(emptySet<String>(), DevicesMismatch(emptySet(), emptyMap()).outsiders(sent))
    }

    @Test
    fun `личный чат и прочие отказы — без участников`() {
        val personal = """{"code":"devices_mismatch","missing":[{"to":"peer","device_no":2}],"extra":[]}"""
        assertNull(BackendJson.format.decodeFromString(ErrorDto.serializer(), personal).mismatch())
        assertNull(BackendJson.format.decodeFromString(ErrorDto.serializer(), """{"code":"not_found"}""").mismatch())
    }

    @Test
    fun `повтор правки идёт без новичка, устройство Бори обновлено`() = runTest {
        val all = mutableMapOf<String, KeysUploadDto>()
        val keys = Keys("alice", all, contacts = mapOf("c-bob" to "bob"), members = mapOf("vera" to "vera"))
        val alice = E2eEngine(E2eStore(Memory()), keys) { 1_000L }
        val others = listOf("bob", "vera").map { E2eEngine(E2eStore(Memory()), Keys(it, all)) { 1_000L } }
        for (e in others + alice) assertTrue(e.ready())
        val server = FakeMessagesBackend()
        // Первый отказ — и у Бори сменилось устройство, и Вера лишняя.
        val mismatch = DevicesMismatch(setOf("bob"), mapOf("vera" to setOf(1), "bob" to setOf(1)))
        val refusal = BackendError.Http(409, BackendErrorCode.DEVICES_MISMATCH, "mismatch", mismatch = mismatch)
        server.sealedEditFailure = { sent -> refusal.takeIf { sent.any { it.memberId == "vera" } } }
        val sealed = SealedMessagesBackend(server, alice, groups = GroupDirectory(Groups(::family), alice, null))
        val result = sealed.edit("m1", "Правка", GroupChat.key(ID), emptyList(), null, false)
        assertTrue(result is BackendResult.Success)
        val tries = server.sealedEdits.map { (_, sent) -> sent.map { it.memberId }.toSet() }
        assertEquals(listOf(setOf("bob", "vera"), setOf("bob")), tries)
    }

    /** Семья глазами Ани: Боря — контакт, Вера вступила позже. */
    private fun family() = GroupViewDto(
        group = GroupDto(id = ID, title = "Семья", myRole = "owner", myMemberId = "alice"),
        members = listOf("alice", "bob", "vera").map {
            val contact = "c-bob".takeIf { _ -> it == "bob" }
            GroupMemberDto(memberId = it, role = "member", contactId = contact, me = it == "alice", devices = listOf(1))
        },
    )

    private companion object {
        const val ID = "11111111-1111-1111-1111-111111111111"
    }
}
