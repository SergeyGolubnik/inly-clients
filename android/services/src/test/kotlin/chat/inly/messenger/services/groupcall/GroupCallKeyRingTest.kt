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
import org.junit.Assert.assertNull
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
        ring.disconnected("$PEER:1")
        assertFalse(ring.has("$PEER:1"))
    }

    /** Повторный кадр LiveKit об одном подключении не мешает допуску. */
    @Test
    fun `получатели — member_id участников без меня и без повторов`() {
        // В группе три участника, один из них я.
        val ring = ring()
        ring.roster(listOf("$ME:2", "$PEER:1", "$OTHER:1"))
        // Собственный member_id исключаем независимо от номера подключения.
        val first = requireNotNull(ring.connected(listOf("$PEER:1", "$PEER:1", "$ME:3", "$OTHER:1")))
        assertEquals(setOf(PEER, OTHER), first.newcomers)
        assertEquals(listOf(PEER, OTHER), ring.recipients(first))
    }

    /** Перенос аккаунта сохраняет member_id, но меняет identity в LiveKit. */
    @Test
    fun `старый и новый телефон в одном звонке — дождаться выхода старого и не гасить новый повтором`() {
        // Участники подтверждены обоими источниками.
        val ring = live()
        // Уход первым подтвердил Inly.
        val next = requireNotNull(ring.roster(listOf("$ME:2", "$OTHER:1")))
        assertTrue(next.newcomers.isEmpty())
        assertEquals(listOf(OTHER), ring.recipients(next))
        assertFalse(ring.accept(GroupCallKey(GROUP, CALL, PEER, "$PEER:1", ByteArray(32), 0)))
        assertNull(ring.roster(listOf("$ME:2", "$PEER:2", "$OTHER:1")))
        assertNull(ring.connected(listOf("$PEER:2")))
        // Поздний выход старого подключения разблокировал новое.
        val back = requireNotNull(ring.disconnected("$PEER:1"))
        assertEquals(setOf(PEER), back.newcomers)
        assertFalse(back.rotate)
        assertNull(ring.connected(listOf("$PEER:1")))
        assertFalse(ring.accept(GroupCallKey(GROUP, CALL, PEER, "$PEER:1", ByteArray(32), 0)))
        assertNull(ring.disconnected("$PEER:1"))
        assertEquals(listOf(PEER), ring.recipients(back))
        assertEquals(1, ring.mine.index)
        assertTrue(requireNotNull(ring.disconnected("$PEER:2")).rotate)
        assertNull(ring.connected(listOf("$PEER:1")))
        assertNull(ring.roster(listOf("$ME:2", "$PEER:1", "$OTHER:1"), ring.mediaRevision))
    }

    /** Если новый телефон вышел первым, остаток снимка со старым телефоном не получает ключ. */
    @Test
    fun oldPhoneCannotReceiveAfterNewOneLeavesFirst() {
        // Обе identity в одном снимке LiveKit.
        val ring = ring()
        ring.roster(listOf("$ME:2", "$PEER:2"))
        assertNull(ring.connected(listOf("$PEER:2", "$PEER:1")))
        assertNull(ring.disconnected("$PEER:2"))
        assertNull(ring.disconnected("$PEER:1"))
        ring.roster(listOf("$ME:2", "$PEER:2"))
        assertEquals(setOf(PEER), requireNotNull(ring.connected(listOf("$PEER:2"))).newcomers)
    }

    /** В одном кадре состава один телефон вышел, другой вошёл. */
    @Test
    fun newcomersAreVerifiedWhenRotationCoincidesWithJoin() {
        // Оба видны в LiveKit, Inly пока подтвердил только первого.
        val ring = ring()
        ring.roster(listOf("$ME:2", "$PEER:1"))
        ring.connected(listOf("$PEER:1", "$OTHER:1"))
        // Ротация должна сохранить необходимость проверки связки вошедшего.
        val next = requireNotNull(ring.roster(listOf("$ME:2", "$OTHER:1")))
        assertTrue(next.rotate)
        assertEquals(setOf(OTHER), next.newcomers)
        assertEquals(listOf(OTHER), ring.recipients(next))
    }

    /** Два собеседника подтверждены сервером и SDK. */
    private fun live() = ring().apply {
        roster(listOf("$ME:2", "$PEER:1", "$OTHER:1"))
        sent(requireNotNull(connected(listOf("$PEER:1", "$OTHER:1"))))
    }

    /** Выход третьего участника может опередить отправку ключа новому телефону. */
    @Test
    fun rotationRetainsChecksUntilNewcomerDeliverySucceeds() {
        // Старый телефон вышел, новый первый раз допущен к рассылке.
        val ring = live()
        ring.roster(listOf("$ME:2", "$OTHER:1"))
        ring.disconnected("$PEER:1")
        ring.roster(listOf("$ME:2", "$PEER:2", "$OTHER:1"))
        // До завершения отправки сменился ключ. Поздний ответ нельзя засчитать.
        val first = requireNotNull(ring.connected(listOf("$PEER:2")))
        val rotation = requireNotNull(ring.disconnected("$OTHER:1"))
        ring.sent(first)
        assertTrue(ring.recipients(first).isEmpty())
        assertEquals(setOf(PEER), rotation.newcomers)
        ring.sent(rotation)
        ring.roster(listOf("$ME:2", "$PEER:2"))
        ring.roster(listOf("$ME:2", "$PEER:2", "$OTHER:1"))
        ring.connected(listOf("$OTHER:1"))
        assertTrue(requireNotNull(ring.disconnected("$OTHER:1")).newcomers.isEmpty())
    }

    /** Команда исключения обогнала отзыв доступа в LiveKit. */
    @Test
    fun serverFirstBlocksOldConnectionAndRotatesOnlyOnce() {
        // Пока старое подключение видно в LiveKit, повторный вход по WS не открывает ему ключи.
        val ring = live()
        // Ключ сменился сразу для оставшегося участника.
        val next = requireNotNull(ring.roster(listOf("$ME:2", "$OTHER:1")))
        assertTrue(next.rotate)
        assertEquals(1, next.key.index)
        assertEquals(listOf(OTHER), ring.recipients(next))
        assertNull(ring.roster(listOf("$ME:2", "$OTHER:1")))
        assertNull(ring.restrict(listOf("$ME:2", "$PEER:1", "$OTHER:1")))
        assertNull(ring.connected(listOf("$PEER:1")))
        assertNull(ring.disconnected("$PEER:1"))
        // Лишь после фактического отключения и возвращения допустим новый ключ.
        ring.roster(listOf("$ME:2", "$PEER:1", "$OTHER:1"))
        // В LiveKit подтверждён повторный вход.
        val back = requireNotNull(ring.connected(listOf("$PEER:1")))
        assertEquals(listOf(PEER), ring.recipients(back))
        assertFalse(back.rotate)
        assertEquals(1, back.key.index)
    }

    /** Сначала участник исчез из SDK. Повторный кадр не вернёт старый ключ. */
    @Test
    fun mediaFirstBlocksEarlyRejoinAndRejectsLateDelivery() {
        // Сразу после смены старое задание на рассылку потеряло силу.
        val ring = live()
        // Первым пришёл выход из LiveKit.
        val next = requireNotNull(ring.disconnected("$PEER:1"))
        assertEquals(listOf(OTHER), ring.recipients(next))
        assertNull(ring.connected(listOf("$PEER:1")))
        assertNull(ring.restrict(listOf("$ME:2", "$PEER:1", "$OTHER:1")))
        assertNull(ring.restrict(listOf("$ME:2", "$OTHER:1")))
        // Новый вход подтверждён обоими источниками.
        val back = requireNotNull(ring.roster(listOf("$ME:2", "$PEER:1", "$OTHER:1")))
        assertEquals(1, back.key.index)
        assertFalse(back.rotate)
        ring.disconnected("$OTHER:1")
        assertTrue(ring.recipients(next).isEmpty())
        assertTrue(ring.recipients(back).isEmpty())
        assertFalse(next.key.key.contentEquals(ring.mine.key))
        assertEquals(2, ring.mine.index)
    }

    /** При обрыве сокета свежий запрос снимает ожидание потерянного кадра выхода. */
    @Test
    fun onlyFreshSnapshotCanConfirmRejoinAfterSocketLoss() {
        // До выхода запрос не мог подтвердить следующий вход.
        val ring = live()
        // Маркер запроса к calls/active.
        val stale = ring.mediaRevision
        ring.disconnected("$PEER:1")
        assertNull(ring.connected(listOf("$PEER:1")))
        assertNull(ring.roster(listOf("$ME:2", "$PEER:1", "$OTHER:1"), stale))
        // Сверка после восстановления канала.
        val back = requireNotNull(ring.roster(listOf("$ME:2", "$PEER:1", "$OTHER:1"), ring.mediaRevision))
        assertEquals(listOf(PEER), ring.recipients(back))
        assertEquals(1, back.key.index)
    }

    /** Вход без установления медиасвязи ещё не открывает доступ к ключу. */
    @Test
    fun pendingAndEarlyMediaWaitForConfirmation() {
        // Зарезервированное место истекло. При новом входе не нужно ждать несуществующего отключения.
        val ring = ring()
        assertNull(ring.roster(listOf("$ME:2", "$OTHER:1")))
        assertNull(ring.roster(listOf("$ME:2")))
        assertNull(ring.connected(listOf("$OTHER:1")))
        // Ключ уходит только после подтверждения состава.
        val first = requireNotNull(ring.roster(listOf("$ME:2", "$OTHER:1")))
        assertEquals(listOf(OTHER), ring.recipients(first))
        assertEquals(0, first.key.index)
    }

    /** Пропустили отзыв и новый вход того же участника. SDK всё ещё показывает старый номер. */
    @Test
    fun replacementBetweenPollsRevokesEvenWhenMemberListIsUnchanged() {
        // До переноса старый телефон получил исходный ключ.
        val ring = live()
        // В составе изменился только номер, без промежуточного выхода.
        val next = requireNotNull(ring.roster(listOf("$ME:2", "$PEER:2", "$OTHER:1")))
        assertTrue(next.rotate)
        assertEquals(listOf(OTHER), ring.recipients(next))
        assertNull(ring.restrict(listOf("$ME:2", "$PEER:1", "$OTHER:1")))
        assertNull(ring.connected(listOf("$PEER:1")))
        assertEquals(1, ring.mine.index)
    }

    /** Старый ответ HTTP и повторный WS не открывают новый ключ при живом WebRTC. */
    @Test
    fun serverExitInvalidatesOutstandingRequestAndOldFrames() {
        // Сверку начали, пока собеседник ещё состоял в группе.
        val ring = live()
        // Снимок этой ревизии запаздывает.
        val revision = ring.mediaRevision
        assertTrue(requireNotNull(ring.restrict(listOf("$ME:2", "$OTHER:1"))).rotate)
        assertNull(ring.roster(listOf("$ME:2", "$PEER:1", "$OTHER:1"), revision))
        assertNull(ring.restrict(listOf("$ME:2", "$PEER:1", "$OTHER:1")))
        assertNull(ring.connected(listOf("$PEER:1")))
        assertEquals(1, ring.mine.index)
    }

    @Test
    fun `кадры group_call и group_call_ended`() {
        val frame = """{"type":"group_call","seq":5,"group_id":"${GROUP.uppercase()}",""" +
            """"call":{"id":"$CALL","group_id":"$GROUP","kind":"video","started_by":"$PEER",""" +
            """"started_at":10,"participants":["$PEER"],"identities":["$PEER:2"],"max_participants":6,"x":1}}"""
        val call = (DeviceChannelParser.parse(frame) as DeviceChannelEvent.GroupCall).call
        assertEquals(CALL, call.id)
        assertEquals(GROUP, call.groupId)
        assertTrue(call.video)
        assertEquals(listOf(PEER), call.participants)
        assertEquals(listOf("$PEER:2"), call.identities)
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
