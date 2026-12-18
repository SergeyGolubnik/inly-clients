/*
 * GroupCallAttemptTest.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: проверяет отзыв доступа при запоздалом HTTP и незавершённом подключении LiveKit.
 * Зачем: после group_call_ended нельзя открывать микрофон или возвращать плашку (ERR-0168).
 * Связи: GroupCallAttempt, GroupCallManager.
 */

package chat.inly.messenger.services.groupcall

import io.livekit.android.events.DisconnectReason
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Управляем порядком отзыва, ответа сервера и входа без доступа к камере и микрофону. */
class GroupCallAttemptTest {
    /** Отзыв без кадра сокета завершает звонок штатно, без запроса на выход. */
    @Test
    fun liveKitRevocationIsNotANetworkFailure() {
        assertTrue(DisconnectReason.DUPLICATE_IDENTITY.serverEnded())
        assertTrue(DisconnectReason.PARTICIPANT_REMOVED.serverEnded())
        assertTrue(DisconnectReason.ROOM_DELETED.serverEnded())
        assertTrue(DisconnectReason.ROOM_CLOSED.serverEnded())
        assertFalse(DisconnectReason.CONNECTION_TIMEOUT.serverEnded())
    }

    /** Ответ на start пришёл после удаления группы. */
    @Test
    fun revokedBeforeStartResponse() = runTest {
        // Сокет опередил HTTP.
        val attempt = GroupCallAttempt()
        attempt.onEnded("room")
        attempt.onEnded("other")
        assertFalse(attempt.connect("room", { error("stale banner") }) { error("stale connection") })
        assertTrue(attempt.revoked("room"))
    }

    /** Состав по WS новее ответа HTTP, но только если содержит меня. */
    @Test
    fun currentRosterWinsOverStaleTokenResponse() {
        // В билете ещё два участника.
        val call = GroupCallInfo("room", "group", false, "me", 1, false, listOf("me", "peer"))
        // Используем только состав и identity.
        val join = GroupCallJoin(call, "", "", "me:1", emptyList())
        // Первый кадр был до входа, второй уже после исключения собеседника.
        val attempt = GroupCallAttempt()
        attempt.observe(call.copy(participants = listOf("peer")))
        assertTrue(attempt.latest(join) === call)
        attempt.observe(call.copy(participants = listOf("me")))
        assertFalse("peer" in attempt.latest(join).participants)
    }

    /** Отзыв прерывает только подключение к удалённой комнате. */
    @Test
    fun revokedWhileConnecting() = runTest {
        // Начали соединение, но ещё не включили микрофон.
        val connecting = CompletableDeferred<Unit>()
        // Отмена должна пройти в дочернюю задачу SDK.
        val stopped = CompletableDeferred<Unit>()
        // Одна попытка входа.
        val attempt = GroupCallAttempt()
        // Внешний запрос должен штатно получить отказ, а не отмениться.
        val connected = async {
            attempt.connect("room", {}) {
                connecting.complete(Unit)
                try {
                    awaitCancellation()
                } finally {
                    stopped.complete(Unit)
                }
            }
        }
        connecting.await()
        attempt.onEnded("room")
        assertFalse(connected.await())
        assertTrue(stopped.isCompleted)
    }

    /** Завершение предыдущего звонка не мешает новому или повторному входу с новым допуском. */
    @Test
    fun unrelatedEndAndFreshAttempt() = runTest {
        // Отозванную попытку не переиспользуем.
        val old = GroupCallAttempt()
        old.onEnded("room")
        // Новая попытка изначально разрешена, в том числе в той же комнате.
        val fresh = GroupCallAttempt()
        fresh.onEnded("previous")
        assertTrue(fresh.connect("room", {}) { true })
        assertFalse(fresh.revoked("room"))
    }
}
