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
import chat.inly.messenger.services.backend.BackendRoute
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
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
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

    /** Номер сети по умолчанию. */
    private var network = 1L

    /** Создание по тем же правилам, что и у менеджера на устройстве. */
    private fun TestScope.lease() = GroupCallLease(ring, { currentTime }, { get() }, { network }) { info, _ ->
        received += info
    }

    /** После остановки опроса выход получает его последний пул без отменённой задачи. */
    @Test
    fun leaveUsesCurrentPollRouteAfterMonitorCancellation() = runTest {
        // Пока сеть прежняя, остаётся общий клиент входа.
        val session = lease()
        assertTrue(session.open())
        assertNull(session.leaveRoute()[BackendRoute])
        // В новой сети запоминаем именно тот пул, через который прошла сверка.
        var polled: BackendRoute? = null
        get = {
            polled = currentCoroutineContext()[BackendRoute]
            BackendResult.Success(call)
        }
        network++
        // Ручное завершение после первой периодической сверки.
        val monitor = launch { session.monitor { error("unexpected expiry") } }
        advanceTimeBy(1_001L)
        monitor.cancel()
        runCurrent()
        assertSame(checkNotNull(polled), session.leaveRoute())
    }

    /** Отмена зависшей сверки на Wi-Fi не должна отменять запрос выхода на том же маршруте. */
    @Test
    fun leaveCanUseRouteOfCancelledPoll() = runTest {
        // Первая сверка проходит на исходной сети.
        val session = lease()
        assertTrue(session.open())
        network++
        // Держим новую сверку до ручного выхода.
        var pending: BackendRoute? = null
        get = {
            pending = currentCoroutineContext()[BackendRoute]
            awaitCancellation()
        }
        // Как при close, отменяем опрос без ожидания завершения.
        val monitor = launch { session.monitor { error("unexpected expiry") } }
        advanceTimeBy(1_001L)
        monitor.cancel()
        withContext(session.leaveRoute()) {
            assertSame(checkNotNull(pending), currentCoroutineContext()[BackendRoute])
            delay(1L)
        }
        assertTrue(monitor.isCancelled)
    }

    /** Переход сразу перед выходом не оставляет старый пул и не продлевает допуск. */
    @Test
    fun leaveChecksNetworkEvenBetweenPolls() = runTest {
        // Сразу после входа и до следующей сверки сменились две сети.
        val session = lease()
        assertTrue(session.open())
        advanceTimeBy(800L)
        network++
        // Новый пул даже до начала следующего опроса.
        val first = checkNotNull(session.leaveRoute()[BackendRoute])
        network++
        // Быстрый обратный переход также отслеживается.
        val second = checkNotNull(session.leaveRoute()[BackendRoute])
        assertNotSame(first, second)
        assertSame(second, session.leaveRoute()[BackendRoute])
        advanceTimeBy(2_200L)
        assertFalse(session.valid())
        assertEquals(listOf(call), received)
    }

    /** Запрос на старом интерфейсе завис. Новая сверка получает отдельный пул и свой срок от отправки. */
    @Test
    fun handoverCancelsStalledPollAndRenewsOnNewRoute() = runTest {
        // Отправки и отмена по виртуальным часам.
        val starts = mutableListOf<Long>()
        val stops = mutableListOf<Long>()
        val routes = mutableListOf<BackendRoute?>()
        var cancelled = false
        get = {
            starts += currentTime
            routes += currentCoroutineContext()[BackendRoute]
            if (starts.size == 2) {
                try {
                    awaitCancellation()
                } finally {
                    cancelled = true
                }
            }
            BackendResult.Success(call)
        }
        // Смена сети во время второй сверки и ещё одна между проверками.
        val session = lease()
        assertTrue(session.open())
        launch { session.monitor { stops += currentTime } }
        advanceTimeBy(1_500L)
        network++
        advanceTimeBy(1_600L)
        assertTrue(cancelled)
        assertTrue(session.valid())
        assertEquals(listOf(0L, 1_000L, 2_000L, 3_000L), starts)
        assertEquals(null, routes[1])
        assertTrue(routes[2] != null && routes[2] === routes[3])
        network++
        advanceTimeBy(1_000L)
        assertTrue(routes[4] != null && routes[4] !== routes[3])
        get = { BackendResult.Failure(BackendError.Network) }
        advanceTimeBy(3_000L)
        assertEquals(listOf(7_000L), stops)
    }

    /** Сам переход не продлевает допуск даже при доступном LiveKit. */
    @Test
    fun noConfirmationAfterHandoverStopsAtOriginalDeadline() = runTest {
        // Оба HTTP-запроса без ответа.
        val session = lease()
        assertTrue(session.open())
        get = { awaitCancellation() }
        // Момент остановки по часам теста.
        val stops = mutableListOf<Long>()
        launch { session.monitor { stops += currentTime } }
        advanceTimeBy(1_500L)
        network++
        advanceTimeBy(1_501L)
        assertFalse(session.valid())
        assertEquals(listOf(3_000L), stops)
        assertEquals(listOf(call), received)
    }

    /** Свежий запрет на новом интерфейсе останавливает передачу сразу. */
    @Test
    fun denialAfterHandoverDoesNotWaitForDeadline() = runTest {
        // До перехода подтверждение было успешным.
        val session = lease()
        assertTrue(session.open())
        network++
        get = { BackendResult.Failure(BackendError.Http(403, null, "denied")) }
        // Запрет получили уже на первой периодической проверке.
        val stops = mutableListOf<Long>()
        launch { session.monitor { stops += currentTime } }
        advanceTimeBy(1_001L)
        assertFalse(session.valid())
        assertEquals(listOf(1_000L), stops)
    }

    /** Задержка больше периода на стабильной сети допустима в пределах трёх секунд. */
    @Test
    fun slowResponseOnSameNetworkKeepsOriginalSendTime() = runTest {
        // Отправка в 1000, ответ в 2400, после него сеть недоступна.
        val session = lease()
        assertTrue(session.open())
        get = {
            delay(1_400L)
            get = { BackendResult.Failure(BackendError.Network) }
            BackendResult.Success(call)
        }
        // Момент остановки по часам теста.
        val stops = mutableListOf<Long>()
        launch { session.monitor { stops += currentTime } }
        advanceTimeBy(4_001L)
        assertEquals(listOf(4_000L), stops)
        assertEquals(listOf(call, call), received)
    }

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
