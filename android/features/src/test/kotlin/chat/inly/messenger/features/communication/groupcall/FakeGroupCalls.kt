/*
 * FakeGroupCalls.kt
 * Inly Android · Features · Тесты · Групповой звонок
 *
 * Что делает: фейк групповых звонков для тестов экрана и чата: состояние, идущие звонки, журнал вызовов; комнаты и
 * видеодорожек нет (null) — LiveKit в тестах не нужен.
 * Зачем: экран звонка и плашка «Идёт звонок» читают состояние и дёргают микрофон, камеру и выход — тесту нужен этот
 * набор без сети (правило «один тип на файл»: фейк живёт отдельно от своих тестов).
 * Связи: пользуется GroupCallViewModelTest и GroupChatViewModelTest; реализует GroupCalls из :services.
 */

package chat.inly.messenger.features.communication.groupcall

import chat.inly.messenger.services.groupcall.GroupCallInfo
import chat.inly.messenger.services.groupcall.GroupCallState
import chat.inly.messenger.services.groupcall.GroupCalls
import io.livekit.android.room.Room
import io.livekit.android.room.track.VideoTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Групповые звонки под тестом. */
internal class FakeGroupCalls : GroupCalls {
    /** Мой звонок: фаза, участники, микрофон и камера. */
    val mutableState = MutableStateFlow(GroupCallState())

    /** Идущие звонки групп: id группы → звонок. */
    val mutableActive = MutableStateFlow<Map<String, GroupCallInfo>>(emptyMap())

    /** Вызовы по порядку: «операция аргументы». */
    val calls: MutableList<String> = mutableListOf()

    /** Ответ `start` и `join`: `false` — сервер отказал (причина — `error` состояния). */
    var succeeds: Boolean = true

    override val state: StateFlow<GroupCallState> = mutableState

    override val active: StateFlow<Map<String, GroupCallInfo>> = mutableActive

    override val liveRoom: Room? = null

    override suspend fun start(groupId: String, video: Boolean): Boolean {
        calls += "start $groupId $video"
        return succeeds
    }

    override suspend fun join(callId: String, video: Boolean): Boolean {
        calls += "join $callId $video"
        return succeeds
    }

    override suspend fun leave() {
        calls += "leave"
        mutableState.update { it.copy(phase = GroupCallState.Phase.ENDED, participants = emptyList()) }
    }

    override suspend fun refreshActive(groupId: String) {
        calls += "refreshActive $groupId"
    }

    override fun setMicrophone(on: Boolean) {
        calls += "mic $on"
        mutableState.update { it.copy(micOn = on) }
    }

    /** Системный ответ приходит отдельно от нажатия. */
    override suspend fun toggleSpeaker(callId: String): Boolean {
        calls += "speaker $callId"
        return succeeds
    }

    override fun setCamera(on: Boolean) {
        calls += "camera $on"
        mutableState.update { it.copy(cameraOn = on) }
    }

    override fun switchCamera() {
        calls += "switchCamera"
    }

    override fun videoTrack(identity: String?): VideoTrack? = null
}
