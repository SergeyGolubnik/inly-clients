/*
 * GroupCallWatchTest.kt
 * Inly Desktop · Тесты · Групповые звонки
 *
 * Что проверяет: наблюдатель идущих звонков (C-0071 Ф7) — кадры `group_call`/`group_call_ended`, ответ сервера
 * `calls/active`, чужой конец звонка не гасит новый, отказ сети карту не трогает.
 */

package chat.inly.messenger.services.groupcall

import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GroupCallWatchTest {
    /** Сервер с заданным ответом `active`. */
    private class FakeBackend(var answer: BackendResult<GroupCallInfo?>) : GroupCallsBackend {
        override suspend fun start(groupId: String, clientId: String, video: Boolean) = error("unused")
        override suspend fun join(callId: String) = error("unused")
        override suspend fun decline(callId: String) = error("unused")
        override suspend fun leave(callId: String) = error("unused")
        override suspend fun active(groupId: String) = answer
    }

    private fun call(id: String, group: String = "G1", people: Int = 2, ended: Boolean = false) =
        GroupCallInfo(id, group, video = false, startedBy = "m1", startedAt = 1L, ended = ended,
            participants = List(people) { "m$it" })

    @Test fun framesAddAndRemoveCall() {
        val watch = GroupCallWatch(FakeBackend(BackendResult.Success(null)))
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

    @Test fun refreshFollowsServer() = runBlocking {
        val backend = FakeBackend(BackendResult.Success(call("c1")))
        val watch = GroupCallWatch(backend)
        watch.refresh("G1")
        assertEquals("c1", watch.active.value["g1"]?.id)
        backend.answer = BackendResult.Failure(BackendError.Network)
        watch.refresh("G1")
        assertEquals("network failure keeps the banner", "c1", watch.active.value["g1"]?.id)
        backend.answer = BackendResult.Success(null)
        watch.refresh("G1")
        assertNull(watch.active.value["g1"])
    }
}
