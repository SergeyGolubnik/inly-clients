/*
 * GroupCallLease.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: проверяет право передачи через Inly до публикации и в ходе звонка (ADR-085).
 * Зачем: при одновременной потере сокета, RoomService и сигналинга RTP может продолжаться.
 * Связи: GroupCallManager останавливает комнату, GroupCallKeyRing сверяет полные identity.
 */

package chat.inly.messenger.services.groupcall

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.BackendRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Один допуск на одну комнату. Сетевой запрос не владеет таймером остановки.
 * @property ring ключи только этой попытки входа.
 * @property clock монотонные миллисекунды, включая сон устройства.
 * @property fetch действующий состав непосредственно из Inly.
 * @property network номер текущей сети Android, без привязки сокетов или процесса.
 * @property apply подтверждённый состав и возможная смена ключа.
 */
internal class GroupCallLease(
    private val ring: GroupCallKeyRing,
    private val clock: () -> Long,
    private val fetch: suspend () -> BackendResult<GroupCallInfo?>,
    private val network: () -> Long?,
    private val apply: (GroupCallInfo, GroupCallKeyRing.Delivery?) -> Unit,
) {
    /** Ноль только до открытия. Истечение может первым заметить поток захвата. */
    private val deadline = AtomicLong(0L)

    /** Первая сверка может использовать тёплое соединение входа. После перехода пул только у этой комнаты. */
    private var lastNetwork = network()

    /** Пул текущей сети для сверок и последнего запроса выхода из этой комнаты. */
    private var route: CoroutineContext = EmptyCoroutineContext

    /** Между последней сверкой и нажатием «Выйти» сеть могла снова смениться. */
    fun leaveRoute(): CoroutineContext = routeFor(network())

    /** Выход может совпасть с началом сверки. Под блокировкой только выбор пула, без HTTP. */
    @Synchronized
    private fun routeFor(current: Long?): CoroutineContext {
        if (current != lastNetwork) {
            lastNetwork = current
            route = BackendRoute()
        }
        return route
    }

    /** Без блокировок и диспетчеров. Просроченный допуск нельзя оживить запоздалым ответом. */
    fun valid(): Boolean {
        while (true) {
            // Если за время проверки срок уже сменился, проверяем новый.
            val until = deadline.get()
            if (until <= 0L) return false
            if (clock() < until) return deadline.get() > 0L
            if (deadline.compareAndSet(until, STOPPED)) return false
        }
    }

    /** Согласовано с принятием снимка. Не ждём HTTP, блокировку менеджера или SDK. */
    fun revoke() {
        synchronized(ring) { deadline.set(STOPPED) }
    }

    /** До подтверждения не публикуем ни одной дорожки. */
    suspend fun open(): Boolean = withTimeoutOrNull(TTL_MS) {
        while (deadline.get() == 0L && checkRoster()) {
            if (deadline.get() == 0L) delay(PERIOD_MS)
        }
        valid()
    } == true

    /** По истечении срока сначала останавливаем медиа, затем отменяем зависшую сверку. */
    suspend fun monitor(stop: () -> Unit): Unit = coroutineScope {
        // Отдельная корутина: даже неотменяемый HTTP не должен задержать stop().
        val poll = launch {
            // Следующая проверка назначена от старта первой, не от её завершения.
            var next = deadline.get() - TTL_MS + PERIOD_MS
            while (isActive && valid()) {
                delay((next - clock()).coerceAtLeast(0L))
                next = clock() + PERIOD_MS
                if (!valid() || !checkRoster()) {
                    revoke()
                    break
                }
            }
        }
        try {
            while (valid() && !poll.isCompleted) {
                withTimeoutOrNull(deadline.get() - clock()) { poll.join() }
            }
        } finally {
            revoke()
            poll.cancel()
        }
        stop()
    }

    /** Неожиданный сбой чтения тоже не оставляет передачу без контроля. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun read(): BackendResult<GroupCallInfo?> = try {
        fetch()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        AppLog.note("звонок группы: сбой сверки (${failure.javaClass.simpleName})")
        BackendResult.Failure(BackendError.Network)
    }

    /** При смене сети не ждём старый сокет до истечения допуска. Медленный ответ на той же сети допустим. */
    private suspend fun readOnNetwork(): BackendResult<GroupCallInfo?> = coroutineScope {
        // Меняем пул до отправки, даже если сеть сменилась между двумя запросами.
        val current = network()
        // Проверка смены сети только у долгого запроса. Отмена до следующей сверки вызывает Call.cancel().
        val pending = async(routeFor(current)) {
            if (deadline.get() == 0L || valid()) read() else BackendResult.Failure(BackendError.Network)
        }
        withTimeoutOrNull(PERIOD_MS) { pending.await() } ?: if (network() != current && !pending.isCompleted) {
            pending.cancel()
            BackendResult.Failure(BackendError.Network)
        } else {
            pending.await()
        }
    }

    /** Отсчёт от начала запроса не позволяет запоздалому ответу дать ещё три секунды. */
    private suspend fun checkRoster(): Boolean {
        // Сокет и выход в SDK могут опередить ответ.
        val revision = ring.mediaRevision
        // Начало запроса, до любой сетевой работы.
        val sent = clock()
        // Последовательные запросы не накапливаются даже при зависании транспорта.
        val result = readOnNetwork()
        currentCoroutineContext().ensureActive()
        if (result is BackendResult.Failure) {
            // Отказ в доступе окончательный. Сетевой сбой не продлевает прежний допуск.
            val status = (result.error as? BackendError.Http)?.status
            return status !in DENIED && (deadline.get() == 0L || valid())
        }
        // Тот же member_id с другим номером не подтверждает наше подключение.
        return accept((result as BackendResult.Success).value, sent, revision)
    }

    /** Проверка ревизии и обновление состава атомарны относительно события сокета. */
    private fun accept(call: GroupCallInfo?, sent: Long, revision: Long): Boolean {
        if (call == null || !matches(call)) return false
        // Даже первый ответ должен укладываться в срок запроса.
        val next = sent + TTL_MS
        if (clock() >= next) return false
        return synchronized(ring) {
            // Пока ждали кольцо, могла истечь предыдущая сверка или прийти остановка.
            val previous = deadline.get()
            // Обе границы проверяем на одних часах, уже под блокировкой состава.
            val now = clock()
            when {
                now >= next || previous != 0L && now >= previous -> false
                revision != ring.mediaRevision -> true
                !deadline.compareAndSet(previous, next) -> false
                else -> {
                    apply(call, ring.roster(call.identities, revision))
                    true
                }
            }
        }
    }

    /** Не принимать неполный или неоднозначный снимок. */
    private fun matches(call: GroupCallInfo): Boolean =
        !call.ended && call.id == ring.callId && call.groupId == ring.groupId &&
            ring.identity in call.identities && call.participants.toSet().size == call.participants.size &&
            call.identities.map(::memberOf) == call.participants

    /** Времена в миллисекундах по protocol/group-calls.md. */
    private companion object {
        /** Окончательный запрет для данной попытки, включая незавершённое открытие. */
        const val STOPPED = -1L

        /** Шаг опроса. */
        const val PERIOD_MS = 1_000L

        /** Срок подтверждения. */
        const val TTL_MS = 3_000L

        /** Окончательный отказ. */
        val DENIED = setOf(401, 403, 404, 410)
    }
}
