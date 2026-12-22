/*
 * GroupCallLeaseExpiryRaceTest.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: воспроизводит порядок ERR-0316 с часами и барьерами C-0105.
 * Зачем: остановленный вход не должен получить второй срок или начать ещё один запрос.
 * Связи: GroupCallLease, GroupCallKeyRing.
 */

package chat.inly.messenger.services.groupcall

import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** Ответ второго опроса уже прошёл ensureActive, а монитор принимает решение об остановке. */
class GroupCallLeaseExpiryRaceTest {
    /** На 3970 мс по времени нового запроса оставалось бы ещё 30 мс. */
    @Test(timeout = 20_000L)
    fun expiryThenSuccessCannotReopen() = exercise(3_970L)

    /** Контроль ровно на границе второго запроса. */
    @Test(timeout = 20_000L)
    fun expiryThenSuccessAtRequestLimitCannotReopen() = exercise(4_000L)

    /** Синтетическая комната с подтверждённым участником. */
    private val call = GroupCallInfo(
        id = "call",
        groupId = "group",
        video = false,
        startedBy = "me",
        startedAt = 0L,
        ended = false,
        participants = listOf("me"),
        identities = listOf("me:1"),
    )

    /** Монотонные часы обоих потоков. */
    private val now = AtomicLong()

    /** Владелец таймера отдаёт управление опросу при первом чтении. */
    private val timer = AtomicReference<Thread>()

    /** После ответа следующим обращением к часам будет проверка свежести. */
    private val second = AtomicBoolean()

    /** Опрос дошёл до проверки ответа. */
    private val accepting = CountDownLatch(1)

    /** Монитор уже остановил попытку. */
    private val stopped = CountDownLatch(1)

    /** Форсируем переход часов, пока второй ответ принят транспортом, но ещё не применён. */
    private fun clock(expiry: Long): Long {
        if (timer.compareAndSet(Thread.currentThread(), null)) {
            assertTrue(accepting.await(5, TimeUnit.SECONDS))
            now.set(expiry)
        } else if (second.getAndSet(false)) {
            assertTrue(Thread.currentThread().stackTrace.any { it.methodName == "accept" })
            accepting.countDown()
            assertTrue(stopped.await(5, TimeUnit.SECONDS))
        }
        return now.get()
    }

    /** Проверяем и результат monitor, и побочные действия до его возврата. */
    private fun exercise(expiry: Long) {
        // Учитываем каждый запрос, даже отменённый сразу после старта.
        val requests = AtomicInteger()
        // Учитываем применение снимка, даже если его срок уже сброшен к концу теста.
        val applied = AtomicInteger()
        // Отдельное кольцо и одна попытка на каждый сценарий.
        val lease = GroupCallLease(
            GroupCallKeyRing("group", "call", "me:1"),
            { clock(expiry) },
            {
                if (requests.incrementAndGet() == 2) second.set(true)
                BackendResult.Success(call)
            },
            { 1L },
        ) { _, _ -> applied.incrementAndGet() }
        Executors.newFixedThreadPool(3).asCoroutineDispatcher().use { workers ->
            runBlocking {
                assertTrue(lease.open())
                now.set(1_000L)
                withContext(workers) {
                    timer.set(Thread.currentThread())
                    lease.monitor {
                        assertFalse(lease.valid())
                        stopped.countDown()
                    }
                }
                assertFalse(lease.open())
            }
        }
        assertEquals(2, requests.get())
        assertEquals(1, applied.get())
        assertFalse(lease.valid())
    }
}
