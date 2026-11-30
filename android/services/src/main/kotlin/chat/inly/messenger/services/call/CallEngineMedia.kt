/*
 * CallEngineMedia.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: звук звонка в движке — запуск после ответа, фокус и маршрут звука (телефон у уха, динамик, гарнитура),
 * микрофон выкл., удержание (входящий сотовый, потеря фокуса), «Начинать звонок на динамике».
 * Зачем: звук и видео звонка идут в WebRTC (ADR-015): конвейер звука держит только фокус и маршрут; удержание
 * останавливает звук и сообщает собеседнику, а «Продолжить» возвращает его (ERR-0210 iOS: сотовый положили — звонок не
 * должен остаться на удержании навсегда).
 * Связи: расширения LiveCallEngine; AudioPipeline (liveAudio — маршрут, фокус и гарнитура), CallSignalClient.
 * Каталог `audio/route` не менялся.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.call.CallFailure
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.services.audio.AudioInputPreference
import chat.inly.messenger.services.audio.AudioInterruption
import chat.inly.messenger.services.audio.AudioPipelineError
import chat.inly.messenger.services.audio.AudioPipelineEvent
import chat.inly.messenger.services.audio.route.AudioEndpointKind
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** Ответили: таймер, звук. */
internal fun LiveCallEngine.activateCall() {
    update {
        it.copy(phase = CallPhase.Active, peerConnected = true, answeredAtMillis = clock.nowMillis(), warning = null)
    }
    AppLog.note("звонок: идёт")
    // Системе — «разговор начался».
    systemKey?.let(system::reportActive)
    startMedia()
    startVideoIfAvailable()
}

/** Запускает звук звонка; ошибка звука кончает звонок. */
internal fun LiveCallEngine.startMedia() {
    mediaJob?.cancel()
    mediaJob = callScope.launch {
        // Причина, по которой звук не запустился; `null` — запущен.
        val error = startAudio()
        if (error != null) {
            AppLog.note("звонок: звук не запустился — $error")
            return@launch fail(error.toCallFailure())
        }
        publishRoute()
        applyStartOnSpeaker()
        launch { audio.events.collect { event -> handleAudioEvent(event) } }
        launch { audio.state.collect { publishRoute() } }
    }
}

/**
 * Запускает звук. Самоуправляемый звонок Telecom держит фокус звука сам: тогда конвейер его не просит; если же система
 * фокус не удержала, а свой запрос получил отказ — звук запускается без фокуса: звонок не должен молчать из-за фокуса.
 */
private suspend fun LiveCallEngine.startAudio(): AudioPipelineError? {
    // Фокус за звонок держит система: свой запрос не нужен.
    val systemHolds = systemKey?.let(system::holdsAudioFocus) == true
    // Микрофон и динамик держит WebRTC (ADR-015): конвейер — только фокус и маршрут.
    val first = audio.start(routePreference, ownsFocus = !systemHolds)
    if (first != AudioPipelineError.FOCUS_DENIED || systemKey == null) return first
    AppLog.note("звонок: фокус звука занят системным звонком — запускаю без своего фокуса")
    return audio.start(routePreference, ownsFocus = false)
}

/** Останавливает звук и циклы; очереди забываются. */
internal fun LiveCallEngine.stopMedia() {
    mediaJob?.cancel()
    mediaJob = null
    audio.stop()
}

/** Отказ звука → отказ звонка. */
private fun AudioPipelineError.toCallFailure(): CallFailure = when (this) {
    AudioPipelineError.NO_MICROPHONE -> CallFailure.MicrophoneDenied
    AudioPipelineError.FOCUS_DENIED -> CallFailure.CallerBusy
    AudioPipelineError.NO_OUTPUT, AudioPipelineError.BUSY -> CallFailure.Server("audio_${name.lowercase()}", 0)
}

/** Звук оборвался сам: чужой звук (сотовый, другое приложение) — удержание; микрофон пропал — конец звонка. */
private fun LiveCallEngine.handleAudioEvent(event: AudioPipelineEvent) {
    when (event) {
        is AudioPipelineEvent.Interrupted -> when (event.reason) {
            AudioInterruption.SYSTEM -> {
                AppLog.note("звонок: звук забрала система — удержание")
                systemKey?.let { system.reportHold(it, true) }
                setHold(true)
            }
            AudioInterruption.MICROPHONE_LOST -> {
                AppLog.note("звонок: микрофон пропал — завершаю")
                hangUpCall()
            }
        }
    }
}

/** Управление звонком: микрофон, удержание, звук. */
internal fun LiveCallEngine.applyControl(control: CallControl) {
    when (control) {
        is CallControl.Mute -> setMuted(control.muted)
        is CallControl.Hold -> setHold(control.onHold)
        CallControl.ResumeFromHold -> {
            systemKey?.let { system.reportHold(it, false) }
            setHold(false)
        }
        is CallControl.SelectRoute -> selectRoute(control.route)
        is CallControl.Camera, CallControl.SwitchCamera, CallControl.CameraDenied, is CallControl.AppForeground ->
            applyCameraControl(control)
    }
}

/** Микрофон выкл./вкл.: собеседник видит «Звук выкл.»; невысказанное при выключении забывается. */
private fun LiveCallEngine.setMuted(muted: Boolean) {
    if (mutableState.value.isMuted == muted) return
    update { it.copy(isMuted = muted) }
    relay?.send(CallCommand.Mute(muted))
    video?.setMicrophone(!muted && !mutableState.value.isOnHold)
}

/** Удержание и возврат: собеседнику — `hold` / `resume`, звук — стоп / старт. */
private fun LiveCallEngine.setHold(onHold: Boolean) {
    // Состояние звонка на момент решения.
    val current = mutableState.value
    if (!current.phase.isLive || current.phase == CallPhase.Incoming || current.isOnHold == onHold) return
    update { it.copy(isOnHold = onHold) }
    relay?.send(CallCommand.Hold(onHold))
    video?.setMicrophone(!onHold && !current.isMuted)
    AppLog.note(if (onHold) "звонок: на удержании" else "звонок: снят с удержания")
    if (onHold) stopMedia() else startMedia()
}

/**
 * «Начинать звонок на динамике» (Настройки → «Звонки»): без гарнитуры и пока человек сам не выбрал маршрут звонок
 * переходит с уха на динамик.
 */
private fun LiveCallEngine.applyStartOnSpeaker() {
    // Состояние звонка после запуска звука.
    val current = mutableState.value
    if (!env.startsOnSpeaker() || routePreference != AudioInputPreference.CALL) return
    if (current.route == CallRoute.EARPIECE && !current.hasHeadset) selectRoute(CallRoute.SPEAKER)
}

/** Меню «Звук»: телефон у уха, динамик, гарнитура; успех — только когда система включила маршрут. */
private fun LiveCallEngine.selectRoute(route: CallRoute) {
    // Предпочтение конвейера для выбранного маршрута.
    val preference = when (route) {
        CallRoute.EARPIECE -> AudioInputPreference.EARPIECE
        CallRoute.SPEAKER -> AudioInputPreference.PHONE
        CallRoute.HEADSET -> AudioInputPreference.HEADSET_FIRST
    }
    callScope.launch {
        if (audio.changeRoute(preference)) routePreference = preference
        publishRoute()
    }
}

/** Настоящий маршрут из состояния звука — в состояние звонка. */
private fun LiveCallEngine.publishRoute() {
    // Состояние звука: куда он играет сейчас.
    val sound = audio.state.value
    // Маршрут для экрана.
    val route = when (sound.output?.kind) {
        null -> null
        AudioEndpointKind.BUILTIN_EARPIECE -> CallRoute.EARPIECE
        AudioEndpointKind.BUILTIN_SPEAKER -> CallRoute.SPEAKER
        else -> CallRoute.HEADSET
    }
    update { it.copy(route = route, hasHeadset = sound.headset != null) }
}
