/*
 * CallModelsTest.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: проверяет типы звонка из :models: причины конца, отказы по кодам сервера, разбор входящего из данных
 * пуша (`sova_*`).
 * Зачем: у каждого кода отказа свой текст (ERR-0214 iOS); плохой `call_id` в пуше не должен стать звонком.
 * Связи: проверяет CallEndReason, CallFailure, CallIncoming.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.models.call.CallFailure
import chat.inly.messenger.models.call.CallIncoming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты типов и правил звонка. */
class CallModelsTest {
    /** Причина сервера → значение; неизвестная → ошибка; перезвонить по ссылке можно после потери связи и ожидания. */
    @Test
    fun endReasonsMapAndRecallRules() {
        assertEquals(CallEndReason.HANGUP_CALLEE, CallEndReason.fromServer("hangup_callee"))
        assertEquals(CallEndReason.RING_TIMEOUT, CallEndReason.fromServer("ring_timeout"))
        assertEquals(CallEndReason.ERROR, CallEndReason.fromServer("something_new"))
        assertEquals(CallEndReason.ERROR, CallEndReason.fromServer(null))
        assertTrue(CallEndReason.LOST_CONNECTION.allowsRecallByLink)
        assertTrue(CallEndReason.WAIT_TIMEOUT.allowsRecallByLink)
        assertFalse(CallEndReason.DECLINED.allowsRecallByLink)
    }

    /** Каждый код отказа сервера даёт свою причину, а не общий «что-то пошло не так». */
    @Test
    fun failureCodesMapToDistinctCauses() {
        assertEquals(CallFailure.CallsOff, CallFailure.from(503, "calls_off", null))
        assertEquals(CallFailure.BalanceEmpty, CallFailure.from(402, "balance_empty", null))
        assertEquals(CallFailure.BalanceLow, CallFailure.from(402, "balance_low", null))
        assertEquals(CallFailure.Unreachable, CallFailure.from(409, "callee_unreachable", null))
        assertEquals(CallFailure.Busy, CallFailure.from(409, "call_busy", null))
        assertEquals(CallFailure.CallerBusy, CallFailure.from(409, "caller_busy", null))
        assertEquals(CallFailure.GroupFull, CallFailure.from(409, "call_group_full", null))
        assertEquals(CallFailure.LinkExpired, CallFailure.from(410, "invite_expired", null))
        assertEquals(CallFailure.CallEnded, CallFailure.from(410, "call_ended", null))
        assertEquals(CallFailure.TooManyCalls(45), CallFailure.from(429, "too_many_calls", 45))
        assertEquals(CallFailure.FreeLimit(60), CallFailure.from(429, "free_call_limit", null))
        assertEquals(CallFailure.FreeLimit(10), CallFailure.from(429, "traffic_limit", 10))
        assertEquals(CallFailure.Server("weird", 418), CallFailure.from(418, "weird", null))
        assertEquals(CallFailure.Server("http_500", 500), CallFailure.from(500, null, null))
        assertTrue(CallFailure.BalanceLow.isBalance)
        assertFalse(CallFailure.Busy.isBalance)
    }

    /** Входящий из данных пуша: поля `sova_*` разобраны, видео, «Сова». */
    @Test
    fun incomingParsesPushData() {
        // Дано: данные пуша звонка.
        val data = mapOf(
            "inly_kind" to "call",
            "inly_call_id" to "0B8F3C1A-2D4E-4F60-9A7B-8C9D0E1F2A3B",
            "inly_contact_id" to "5f0c1d2e",
            "inly_caller" to "sova",
            "inly_lang" to "es",
            "inly_video" to "0",
        )

        // Когда: разобрано.
        val incoming = checkNotNull(CallIncoming.fromData(data))

        // Тогда: id в нижнем регистре, все поля на месте.
        assertEquals("0b8f3c1a-2d4e-4f60-9a7b-8c9d0e1f2a3b", incoming.callId)
        assertEquals("5f0c1d2e", incoming.contactId)
        assertEquals(CallIncoming.Caller.SOVA, incoming.caller)
        assertEquals("es", incoming.language)
        assertFalse(incoming.video)
    }

    /** Пуш без корректного call_id или другого вида — не входящий звонок. */
    @Test
    fun incomingRejectsBadOrForeignPush() {
        assertNull(CallIncoming.fromData(mapOf("inly_kind" to "call", "inly_call_id" to "not-a-uuid")))
        assertNull(CallIncoming.fromData(mapOf("inly_kind" to "call")))
        assertNull(CallIncoming.fromData(mapOf("inly_kind" to "call_missed", "inly_call_id" to UUID)))
        assertNull(CallIncoming.fromData(mapOf("sova_title" to "x", "sova_body" to "y")))
        // Без остальных полей — звонок от контакта без видео.
        val minimal = checkNotNull(CallIncoming.fromData(mapOf("inly_kind" to "call", "inly_call_id" to UUID)))
        assertEquals(CallIncoming(UUID), minimal)
    }

    /** Вид пуша звонка узнаётся для звонка, пропущенного и «открыл ссылку»; чужой пуш — нет. */
    @Test
    fun callPushKindsAreRecognised() {
        assertEquals("call_missed", CallIncoming.kindOf(mapOf("inly_kind" to "call_missed", "inly_call_id" to UUID)))
        assertEquals(
            "call_link_opened",
            CallIncoming.kindOf(mapOf("inly_kind" to "call_link_opened", "inly_call_id" to UUID)),
        )
        assertNull(CallIncoming.kindOf(mapOf("inly_kind" to "call_missed")))
        assertNull(CallIncoming.kindOf(mapOf("inly_kind" to "news", "inly_call_id" to UUID)))
    }

    /** Значения теста. */
    private companion object {
        /** Корректный id звонка. */
        const val UUID = "0b8f3c1a-2d4e-4f60-9a7b-8c9d0e1f2a3b"
    }
}
