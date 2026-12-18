/*
 * GroupCalls.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: то, что экраны видят от групповых звонков (C-0071): мой звонок, идущие звонки групп, вход и выход,
 * микрофон, камера, видео участников.
 * Зачем: экраны и их тесты не зависят от LiveKit-машины — в тестах фейк.
 * Связи: реализация — GroupCallManager.
 */

package chat.inly.messenger.services.groupcall

import io.livekit.android.room.Room
import io.livekit.android.room.track.VideoTrack
import kotlinx.coroutines.flow.StateFlow

/** Групповые звонки для экранов. */
public interface GroupCalls {
    /** Мой звонок. */
    public val state: StateFlow<GroupCallState>

    /** Идущие звонки групп: id группы → звонок (баннер «Идёт звонок»). */
    public val active: StateFlow<Map<String, GroupCallInfo>>

    /** Комната для рендереров видео; `null` — не в звонке. */
    public val liveRoom: Room?

    /** Начать звонок в группе или войти в идущий; `false` — не вышло (причина — `state.error`). */
    public suspend fun start(groupId: String, video: Boolean): Boolean

    /** Войти в звонок [callId]. */
    public suspend fun join(callId: String, video: Boolean = false): Boolean

    /** Выйти из звонка. */
    public suspend fun leave()

    /** Перечитать идущий звонок группы (при открытии чата). */
    public suspend fun refreshActive(groupId: String)

    /** Микрофон. */
    public fun setMicrophone(on: Boolean)

    /** Переключить громкую связь текущего звонка, дождаться подтверждения Android. */
    public suspend fun toggleSpeaker(callId: String): Boolean

    /** Камера. */
    public fun setCamera(on: Boolean)

    /** Передняя ↔ задняя камера. */
    public fun switchCamera()

    /** Видеодорожка участника [identity] (`null` — моя). */
    public fun videoTrack(identity: String?): VideoTrack?
}
