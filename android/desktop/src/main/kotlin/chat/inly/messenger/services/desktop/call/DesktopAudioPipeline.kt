// Звук звонка на десктопе (C-0027 Ф4): голос идёт аудиотреком WebRTC (как на Android после C-0030), устройство —
// системное по умолчанию через AudioDeviceModule webrtc-java. Маршрутов (динамик/ухо/Bluetooth) и фокуса нет.
package chat.inly.messenger.services.desktop.call

import chat.inly.messenger.services.audio.AudioInputPreference
import chat.inly.messenger.services.audio.AudioPipeline
import chat.inly.messenger.services.audio.AudioPipelineError
import chat.inly.messenger.services.audio.AudioPipelineEvent
import chat.inly.messenger.services.audio.AudioPipelineState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

internal class DesktopAudioPipeline : AudioPipeline {
    private val mutable = MutableStateFlow(AudioPipelineState())
    override val state: StateFlow<AudioPipelineState> = mutable
    override val events: Flow<AudioPipelineEvent> = emptyFlow()

    override suspend fun start(preference: AudioInputPreference, ownsFocus: Boolean): AudioPipelineError? {
        mutable.value = AudioPipelineState(isRunning = true)
        return null
    }

    override fun stop() {
        mutable.value = AudioPipelineState()
    }

    override suspend fun changeRoute(preference: AudioInputPreference): Boolean = false
}
