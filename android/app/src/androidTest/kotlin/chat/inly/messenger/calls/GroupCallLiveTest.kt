/*
 * GroupCallLiveTest.kt
 * Inly Android · App · Живая проверка группового звонка (C-0071, Ф3)
 *
 * Что проверяет: на устройстве с учётной записью — вход в звонок группы на проде через GroupCallManager: токен
 * сервера, комната LiveKit, микрофон, состояние LIVE; затем выход. Без аргумента `group_id` — пропускается.
 * Запуск: am instrument -e group_id <id> -e class chat.inly.messenger.calls.GroupCallLiveTest …
 */

package chat.inly.messenger.calls

import android.Manifest
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.services.groupcall.GroupCallState
import chat.inly.messenger.services.groups.GroupResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GroupCallLiveTest {
    @get:Rule val mic: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)

    @Test
    fun startStayLeave() = runBlocking {
        val asked = InstrumentationRegistry.getArguments().getString("group_id")
        assumeTrue("нет group_id — пропуск", asked != null)
        val stay = InstrumentationRegistry.getArguments().getString("stay_s")?.toLong() ?: STAY_S
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as InlyApplication
        val calls = app.container.services.groupCalls
        // `new` — своя группа без участников (устройство не состоит ни в одной).
        val groupId = if (asked == NEW) {
            val made = app.container.services.chat.groups!!.create("C0071 live", emptyList())
            (made as GroupResult.Done).value
        } else {
            asked!!
        }
        Log.i("GcLive", "группа $groupId")
        val started = calls.start(groupId, video = false)
        Log.i("GcLive", "start=$started state=${calls.state.value}")
        assertTrue("не вошли: ${calls.state.value.error}", started)
        assertEquals(GroupCallState.Phase.LIVE, calls.state.value.phase)
        repeat(stay.toInt()) {
            delay(1_000)
            if (it % 5 == 0) Log.i("GcLive", "в звонке: ${calls.state.value.participants}")
        }
        calls.leave()
        Log.i("GcLive", "итог: ${calls.state.value.phase}")
        assertEquals(GroupCallState.Phase.ENDED, calls.state.value.phase)
    }

    private companion object {
        const val STAY_S = 15L
        const val NEW = "new"
    }
}
