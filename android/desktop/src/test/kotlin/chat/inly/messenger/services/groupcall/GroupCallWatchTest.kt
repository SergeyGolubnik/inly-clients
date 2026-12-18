/*
 * GroupCallWatchTest.kt
 * Inly Android · Десктоп · Тесты групповых звонков
 *
 * Что делает: проверяет плашку идущего звонка при позднем входе, пропуске события и восстановлении связи.
 * Зачем: на macOS и Windows состав виден без входа в комнату и должен обновляться при потере событий.
 * Связи: GroupCallWatch, GroupCallsBackend, запрос `calls/active`, кадры `group_call` и `group_call_ended`.
 */

package chat.inly.messenger.services.groupcall

import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Проверки плашки группы на связанном устройстве. */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupCallWatchTest {
    /** Сервер с управляемым порядком ответа и событий сокета. */
    private class FakeBackend : GroupCallsBackend {
        /** Состояние комнаты в момент запроса. */
        var answer: BackendResult<GroupCallInfo?> = BackendResult.Success(null)
        /** Доставить событие, пока ответ ещё в пути. */
        var beforeReply: () -> Unit = {}
        /** Контроль запросов вне выбранной группы или без активной плашки. */
        val requests = mutableListOf<String>()
        /** Десктоп не начинает звонок. */
        override suspend fun start(groupId: String, clientId: String, video: Boolean) = error("unused")
        /** Наблюдателю не нужен билет комнаты. */
        override suspend fun join(callId: String) = error("unused")
        /** Звонок отклоняется на телефоне. */
        override suspend fun decline(callId: String) = error("unused")
        /** Снятие плашки не завершает звонок на телефоне. */
        override suspend fun leave(callId: String) = error("unused")
        /** Возвращает исходный снимок даже после события. */
        override suspend fun active(groupId: String) = answer.also {
            requests += groupId
            beforeReply()
        }
    }

    /** Каждый тест получает независимый сервер. */
    private val backend = FakeBackend()

    /** Наблюдатель с изначально пустой картой звонков. */
    private val watch = GroupCallWatch(backend)

    /** Комната с заданным числом участников. */
    private fun call(id: String, group: String = "G1", people: Int = 2, ended: Boolean = false) =
        GroupCallInfo(id, group, video = false, startedBy = "m1", startedAt = 1L, ended = ended,
            participants = List(people) { "m$it" })

    /** Плашку убирает только завершение её комнаты. */
    @Test fun framesAddAndRemoveCall() {
        watch.onCall(call("c1", people = 3))
        assertEquals(3, watch.active.value["g1"]?.participants?.size)
        watch.onEnded("G1", "old")
        assertEquals("c1", watch.active.value["g1"]?.id)
        watch.onEnded("g1", "c1")
        assertNull(watch.active.value["g1"])
        watch.onCall(call("c2"))
        watch.onCall(call("c2", ended = true))
        assertNull(watch.active.value["g1"])
    }

    /** Смена членства сбрасывает незавершённый запрос, даже если комната ещё жива. */
    @Test fun previousMembershipCannotRestoreCall() = runBlocking {
        watch.onCall(call("c1"))
        backend.answer = BackendResult.Success(call("c1"))
        backend.beforeReply = { watch.forget("G1") }
        assertEquals(false, watch.refresh("g1"))
        assertNull(watch.active.value["g1"])
        backend.beforeReply = {}
        watch.refresh("g1")
        assertEquals("c1", watch.active.value["g1"]?.id)
    }

    /** Отказ сети сохраняет последнее известное состояние. */
    @Test fun refreshFollowsServer() = runBlocking {
        backend.answer = BackendResult.Success(call("c1"))
        watch.refresh("G1")
        assertEquals("c1", watch.active.value["g1"]?.id)
        backend.answer = BackendResult.Failure(BackendError.Network)
        watch.refresh("G1")
        assertEquals("network failure keeps the banner", "c1", watch.active.value["g1"]?.id)
        backend.answer = BackendResult.Success(null)
        watch.refresh("G1")
        assertNull(watch.active.value["g1"])
    }

    /** Поздний вход второго участника виден и после получения старого снимка. */
    @Test fun lateJoinWinsOverEarlierParticipantCount() = runBlocking {
        // На момент запроса в комнате только инициатор.
        val first = call("c1", people = 1)
        backend.answer = BackendResult.Success(first)
        watch.onCall(first)
        backend.beforeReply = { watch.onCall(call("c1", people = 2)) }
        watch.refresh("G1")
        assertEquals(2, watch.active.value["g1"]?.participants?.size)
    }

    /** Завершение может прийти ещё до первого показа плашки. */
    @Test fun endDuringFirstRefreshDoesNotResurrectCall() = runBlocking {
        backend.answer = BackendResult.Success(call("c1"))
        backend.beforeReply = { watch.onEnded("G1", "c1") }
        watch.refresh("g1")
        assertNull(watch.active.value["g1"])
    }

    /** В одной группе за время сверки может смениться комната. */
    @Test fun endOfPreviousCallDoesNotHideNewCallDuringRefresh() = runBlocking {
        backend.answer = BackendResult.Success(call("c2"))
        watch.onCall(call("c1"))
        backend.beforeReply = { watch.onEnded("G1", "c1") }
        watch.refresh("g1")
        assertEquals("c2", watch.active.value["g1"]?.id)
    }

    /** После двух разрывов связи открытая группа догоняет пропущенные события. */
    @Test fun reconnectChecksOpenGroupAfterMissedEndAndStart() = runBlocking<Unit> {
        backend.answer = BackendResult.Success(call("c1", people = 1))
        // Выбор чата не меняется на протяжении теста.
        val selected = MutableStateFlow<String?>("G1")
        val job = launch { watch.watchSelection(selected) }
        try {
            withTimeout(5_000L) {
                watch.active.first { it["g1"]?.id == "c1" }
                // Пока сокет был закрыт, последний участник вышел.
                backend.answer = BackendResult.Success(null)
                watch.onConnected()
                watch.active.first { it["g1"] == null }
                // Другой звонок начался без кадра. Чат не переоткрывали.
                backend.answer = BackendResult.Success(call("c2"))
                watch.onConnected()
                watch.active.first { it["g1"]?.id == "c2" }
            }
        } finally {
            job.cancelAndJoin()
        }
    }

    /** Состав соседней группы обновляется независимо. */
    @Test fun anotherGroupDoesNotInvalidateRefresh() = runBlocking {
        backend.answer = BackendResult.Success(call("c1"))
        backend.beforeReply = { watch.onCall(call("c2", group = "g2")) }
        watch.refresh("G1")
        assertEquals(setOf("g1", "g2"), watch.active.value.keys)
    }

    /** Сокет подключён, но пропустил отзыв телефона и конец звонка. Десктоп видит только состав Inly. */
    @Test fun missingRosterAndEndAreReconciledWithoutReconnect() = runTest {
        backend.answer = BackendResult.Success(call("c1", people = 3))
        backgroundScope.launch { watch.watchSelection(MutableStateFlow("G1")) }
        runCurrent()
        assertEquals(3, watch.active.value["g1"]?.participants?.size)
        backend.answer = BackendResult.Success(call("c1", people = 2))
        advanceTimeBy(5_001)
        assertEquals(2, watch.active.value["g1"]?.participants?.size)
        backend.answer = BackendResult.Success(null)
        advanceTimeBy(5_001)
        assertNull(watch.active.value["g1"])
        advanceTimeBy(30_000)
        assertEquals(listOf("g1", "g1", "g1"), backend.requests)
    }

    /** Два отказа сверки скрывают прежний состав. Восстановление HTTP без событий возвращает актуальную плашку. */
    @Test fun temporaryFailureDoesNotHideAnotherRoomAndPersistentFailureExpiresBanner() = runTest {
        backend.answer = BackendResult.Success(call("c1"))
        backgroundScope.launch { watch.watchSelection(MutableStateFlow("g1")) }
        runCurrent()
        backend.answer = BackendResult.Failure(BackendError.Network)
        advanceTimeBy(5_001)
        assertEquals("c1", watch.active.value["g1"]?.id)
        watch.onCall(call("c2"))
        advanceTimeBy(5_001)
        assertEquals("c2", watch.active.value["g1"]?.id)
        advanceTimeBy(5_001)
        assertNull(watch.active.value["g1"])
        backend.answer = BackendResult.Success(call("c2", people = 1))
        advanceTimeBy(5_001)
        assertEquals(1, watch.active.value["g1"]?.participants?.size)
    }

    /** Ожидаем звонка без опроса пустого чата. При закрытии чата прекращаем все сверки. */
    @Test fun onlyAnOpenGroupWithACallIsPolled() = runTest {
        // Пока звонок известен только у другой группы, у выбранной достаточно первого запроса.
        val selected = MutableStateFlow<String?>("G1")
        backgroundScope.launch { watch.watchSelection(selected) }
        watch.onCall(call("c2", group = "g2"))
        advanceTimeBy(15_000)
        assertEquals(listOf("g1"), backend.requests)
        watch.onCall(call("c1"))
        backend.answer = BackendResult.Success(call("c1"))
        advanceTimeBy(5_001)
        selected.value = null
        advanceTimeBy(30_000)
        assertEquals(listOf("g1", "g1"), backend.requests)
    }
}
