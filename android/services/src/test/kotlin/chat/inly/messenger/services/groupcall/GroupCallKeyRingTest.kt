/*
 * GroupCallKeyRingTest.kt
 * Inly Android · Services · Тесты групповых звонков
 *
 * Что проверяет: правила ключей кадров (protocol/group-calls.md § E2EE кадров) и разбор кадров `group_call`.
 */

package chat.inly.messenger.services.groupcall

import chat.inly.messenger.services.messages.DeviceChannelEvent
import chat.inly.messenger.services.messages.DeviceChannelParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupCallKeyRingTest {
    private var counter = 0
    private fun ring() = GroupCallKeyRing(GROUP, CALL, "$ME:2") { size ->
        val n = counter++
        ByteArray(size) { (n * 3 + it).toByte() }
    }

    @Test
    fun `первый ключ — индекс 0, смена — следующий по кольцу 16 и новый материал`() {
        val ring = ring()
        val first = ring.mine
        assertEquals(0, first.index)
        assertEquals(32, first.key.size)
        assertEquals(ME, first.fromMember)
        var last = first
        repeat(16) { last = ring.rotate() }
        assertEquals(0, last.index) // 16 смен — круг
        assertFalse(first.key.contentEquals(last.key))
        assertNotEquals(GroupCallKeyRing.material(first), GroupCallKeyRing.material(last))
    }

    @Test
    fun `принимаются только ключи этого звонка и не мои, ушедший забывается`() {
        val ring = ring()
        val theirs = GroupCallKey(GROUP, CALL, PEER, "$PEER:1", ByteArray(32), 0)
        assertTrue(ring.accept(theirs))
        assertFalse(ring.accept(theirs.copy(callId = "other")))
        assertFalse(ring.accept(ring.mine))
        assertTrue(ring.has("$PEER:1"))
        assertEquals(1, ring.known().size)
        ring.forget("$PEER:1")
        assertFalse(ring.has("$PEER:1"))
    }

    @Test
    fun `получатели — member_id участников без меня и без повторов`() {
        val to = recipientsOf(listOf("$PEER:1", "$PEER:2", "$ME:3", "$OTHER:1"), "$ME:2")
        assertEquals(listOf(PEER, OTHER), to)
    }

    @Test
    fun `кадры group_call и group_call_ended`() {
        val frame = """{"type":"group_call","seq":5,"group_id":"${GROUP.uppercase()}",""" +
            """"call":{"id":"$CALL","group_id":"$GROUP","kind":"video","started_by":"$PEER",""" +
            """"started_at":10,"participants":["$PEER"],"max_participants":6,"x":1}}"""
        val call = (DeviceChannelParser.parse(frame) as DeviceChannelEvent.GroupCall).call
        assertEquals(CALL, call.id)
        assertEquals(GROUP, call.groupId)
        assertTrue(call.video)
        assertEquals(listOf(PEER), call.participants)
        assertFalse(call.ended)
        val ended = DeviceChannelParser.parse("""{"type":"group_call_ended","group_id":"$GROUP","call_id":"$CALL"}""")
        assertEquals(DeviceChannelEvent.GroupCallEnded(GROUP, CALL), ended)
    }

    private companion object {
        const val GROUP = "11111111-1111-1111-1111-111111111111"
        const val CALL = "dddddddd-dddd-dddd-dddd-dddddddddddd"
        const val ME = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
        const val PEER = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
        const val OTHER = "cccccccc-cccc-cccc-cccc-cccccccccccc"
    }
}
