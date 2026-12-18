/*
 * GroupCallLeaseTest.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: проверяет ограничение передачи по времени и полной identity без LiveKit.
 * Зачем: воспроизводить потерянные события и зависшую сеть с точностью до миллисекунды.
 * Связи: GroupCallLease, GroupCallKeyRing, ADR-085.
 */

package chat.inly.messenger.services.groupcall

import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Часы и запросы контролируются тестом, SDK и реальные секреты не нужны. */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupCallLeaseTest {
    /** Собеседник в комнате на первом телефоне. */
    private val call = GroupCallInfo(
        id = "call",
        groupId = "group",
        video = false,
        startedBy = "me",
        startedAt = 0L,
        ended = false,
        participants = listOf("me", "peer"),
        identities = listOf("me:1", "peer:1"),
    )

    /** Одна попытка входа. */
    private val ring = GroupCallKeyRing("group", "call", "me:1")

    /** Свежие снимки, принятые менеджером. */
    private val received = mutableListOf<GroupCallInfo>()

    /** Сменяемый ответ сервера. */
    private var get: suspend () -> BackendResult<GroupCallInfo?> = { BackendResult.Success(call) }

    /** Создание по тем же правилам, что и у менеджера на устройстве. */
    private fun TestScope.lease() = GroupCallLease(ring, { currentTime }, { get() }) { info, _ -> received += info }

    /** Ни чужая комната, ни совпадение member_id без полного номера не открывают передачу. */
    @Test
    fun firstSnapshotMustConfirmExactSession() = runTest {
        listOf(
            null,
            call.copy(ended = true),
            call.copy(groupId = "other"),
            call.copy(id = "new"),
            call.copy(identities = emptyList()),
            call.copy(identities = listOf("me:2", "peer:1")),
            call.copy(identities = listOf("me:1", "other:1")),
        ).forEach { snapshot ->
            get = { BackendResult.Success(snapshot) }
            assertFalse(lease().open())
        }
        assertTrue(received.isEmpty())
    }

    /** Даже неотменяемый запрос не задерживает остановку и не оживляет истёкший допуск. */
    @Test
    fun stuckHttpDoesNotControlDeadline() = runTest {
        // Успех пришёл с задержкой, отсчёт всё равно от отправки.
        val lease = lease()
        get = {
            delay(650L)
            BackendResult.Success(call)
        }
        assertTrue(lease.open())
        get = {
            withContext(NonCancellable) {
                delay(9_000L)
                BackendResult.Success(call)
            }
        }
        // Время фактического запроса остановки.
        val stops = mutableListOf<Long>()
        launch { lease.monitor { stops += currentTime } }
        advanceTimeBy(2_349L)
        assertTrue(lease.valid())
        advanceTimeBy(1L)
        runCurrent()
        assertFalse(lease.valid())
        assertEquals(listOf(3_000L), stops)
        advanceTimeBy(9_000L)
        assertEquals(listOf(call), received)
        assertEquals(1, stops.size)
    }

    /** Пропущен кадр Inly, нет события LiveKit. Вышедший больше не получает ключ. */
    @Test
    fun missedExitRotatesAndOwnRevocationStopsWithoutWaitingForTimeout() = runTest {
        // Полная identity постороннего пока остаётся в SDK.
        val lease = lease()
        assertTrue(lease.open())
        ring.connected(listOf("peer:1"))
        get = { BackendResult.Success(call.copy(identities = listOf("me:1", "peer:2"))) }
        // Явный отказ прерывает звонок раньше следующего истечения.
        val stops = mutableListOf<Long>()
        launch { lease.monitor { stops += currentTime } }
        advanceTimeBy(1_001L)
        assertEquals(1, ring.mine.index)
        assertTrue(lease.valid())
        get = { BackendResult.Success(null) }
        advanceTimeBy(1_000L)
        assertEquals(listOf(2_000L), stops)
        assertFalse(lease.valid())
    }

    /** Запрос, обогнанный сокетом, не продлевает срок. */
    @Test
    fun staleSuccessAndErrorsDoNotRenew() = runTest {
        // После старта по-прежнему виден тот же участник.
        val lease = lease()
        assertTrue(lease.open())
        ring.connected(listOf("peer:1"))
        get = {
            ring.restrict(listOf("me:1"))
            BackendResult.Success(call)
        }
        // Сокет опередил успешный HTTP, остальные попытки без ответа.
        val stops = mutableListOf<Long>()
        launch { lease.monitor { stops += currentTime } }
        advanceTimeBy(1_001L)
        get = { BackendResult.Failure(BackendError.Network) }
        advanceTimeBy(2_000L)
        assertEquals(1, ring.mine.index)
        assertEquals(listOf(3_000L), stops)
        assertEquals(listOf(call), received)
    }
}
