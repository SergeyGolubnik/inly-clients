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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Один допуск на одну комнату. Сетевой запрос не владеет таймером остановки.
 * @property ring ключи только этой попытки входа.
 * @property clock монотонные миллисекунды, включая сон устройства.
 * @property fetch действующий состав непосредственно из Inly.
 * @property apply подтверждённый состав и возможная смена ключа.
 */
internal class GroupCallLease(
    private val ring: GroupCallKeyRing,
    private val clock: () -> Long,
    private val fetch: suspend () -> BackendResult<GroupCallInfo?>,
    private val apply: (GroupCallInfo, GroupCallKeyRing.Delivery?) -> Unit,
) {
    /** Только один последовательный опрос меняет срок. */
    @Volatile
    private var deadline = 0L

    /** Ручное включение камеры и микрофона также требует действующего допуска. */
    fun valid(): Boolean = clock() < deadline

    /** До подтверждения не публикуем ни одной дорожки. */
    suspend fun open(): Boolean = withTimeoutOrNull(TTL_MS) {
        while (deadline == 0L && checkRoster()) {
            if (deadline == 0L) delay(PERIOD_MS)
        }
        valid()
    } == true

    /** По истечении срока сначала останавливаем медиа, затем отменяем зависшую сверку. */
    suspend fun monitor(stop: () -> Unit): Unit = coroutineScope {
        // Отдельная корутина: даже неотменяемый HTTP не должен задержать stop().
        val poll = launch {
            // Следующая проверка назначена от старта первой, не от её завершения.
            var next = deadline - TTL_MS + PERIOD_MS
            while (isActive && valid()) {
                delay((next - clock()).coerceAtLeast(0L))
                next = clock() + PERIOD_MS
                if (!valid() || !checkRoster()) break
            }
        }
        while (valid() && !poll.isCompleted) {
            withTimeoutOrNull(deadline - clock()) { poll.join() }
        }
        deadline = 0L
        stop()
        poll.cancel()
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

    /** Отсчёт от начала запроса не позволяет запоздалому ответу дать ещё три секунды. */
    private suspend fun checkRoster(): Boolean {
        // Сокет и выход в SDK могут опередить ответ.
        val revision = ring.mediaRevision
        // Начало запроса, до любой сетевой работы.
        val sent = clock()
        // Последовательные запросы не накапливаются даже при зависании транспорта.
        val result = read()
        currentCoroutineContext().ensureActive()
        if (result is BackendResult.Failure) {
            // Отказ в доступе окончательный. Сетевой сбой не продлевает прежний допуск.
            val status = (result.error as? BackendError.Http)?.status
            return status !in DENIED && (deadline == 0L || valid())
        }
        // Тот же member_id с другим номером не подтверждает наше подключение.
        return accept((result as BackendResult.Success).value, sent, revision)
    }

    /** Проверка ревизии и обновление состава атомарны относительно события сокета. */
    private fun accept(call: GroupCallInfo?, sent: Long, revision: Long): Boolean {
        if (call == null || !matches(call)) return false
        if (clock() >= sent + TTL_MS || deadline != 0L && !valid()) return false
        synchronized(ring) {
            if (revision == ring.mediaRevision) {
                deadline = sent + TTL_MS
                apply(call, ring.roster(call.identities, revision))
            }
        }
        return true
    }

    /** Не принимать неполный или неоднозначный снимок. */
    private fun matches(call: GroupCallInfo): Boolean =
        !call.ended && call.id == ring.callId && call.groupId == ring.groupId &&
            ring.identity in call.identities && call.participants.toSet().size == call.participants.size &&
            call.identities.map(::memberOf) == call.participants

    /** Времена в миллисекундах по protocol/group-calls.md. */
    private companion object {
        /** Шаг опроса. */
        const val PERIOD_MS = 1_000L

        /** Срок подтверждения. */
        const val TTL_MS = 3_000L

        /** Окончательный отказ. */
        val DENIED = setOf(401, 403, 404, 410)
    }
}
