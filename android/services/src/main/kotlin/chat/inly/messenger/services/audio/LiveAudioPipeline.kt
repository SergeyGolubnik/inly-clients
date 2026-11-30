/*
 * LiveAudioPipeline.kt
 * Inly Android · Services · Звук
 *
 * Что делает: ведёт маршрут, фокус и гарнитуру звука звонка: берёт фокус звука, включает гарнитуру или динамик
 * телефона, следует за сменой устройств и сообщает звонку, если звук забрала система.
 * Зачем: один владелец маршрута для звонка, который переживает отключение гарнитуры и сообщает о звонке; порядок
 * шагов и решения проверяются фейками, железо — только стендом. Сам звук ведёт WebRTC (ADR-015), конвейер его не
 * касается. Создание объекта звук не трогает и разрешений не просит.
 * Связи: реализует AudioPipeline; маршрут — LiveAudioRouter, фокус — AudioFocusController, устройства —
 * AudioDeviceMonitor.
 */

package chat.inly.messenger.services.audio

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.core.util.DispatcherProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Маршрут, фокус и гарнитура звука звонка.
 *
 * @property router выбор и включение маршрута.
 * @property focus фокус звука.
 * @property devices наблюдение за подключением и отключением устройств.
 * @property scope область приложения: в ней живёт слежение за фокусом и устройствами.
 * @property dispatchers диспетчеры: всё состояние конвейера меняется на главном.
 */
internal class LiveAudioPipeline(
    private val router: LiveAudioRouter,
    private val focus: AudioFocusController,
    private val devices: AudioDeviceMonitor,
    private val scope: CoroutineScope,
    private val dispatchers: DispatcherProvider,
) : AudioPipeline {
    /** Изменяемое состояние конвейера. */
    private val mutableState = MutableStateFlow(AudioPipelineState())

    /** События для движка; без подписчика не копятся — следующий разговор чужих событий не получит. */
    private val mutableEvents = MutableSharedFlow<AudioPipelineEvent>(extraBufferCapacity = EVENT_BUFFER)

    /** Фокус звука взят (а с ним, возможно, маршрут): есть что возвращать системе. */
    private var acquired = false

    /** Предпочтение, с которым запущен разговор; применяется заново после смены устройств. */
    private var preference = AudioInputPreference.HEADSET_FIRST

    /** Фокус звука берёт и возвращает сам конвейер; `false` — его держит система (звонок Telecom). */
    private var ownsFocus = true

    /** Идёт запуск: второй запуск в это время получает отказ «занято». */
    private var starting = false

    /** Слежение за фокусом и устройствами на время разговора. */
    private var watchers: Job? = null

    /** Состояние: запущен ли звук, маршрут, гарнитура. */
    override val state: StateFlow<AudioPipelineState> = mutableState.asStateFlow()

    /** События: звук оборвался. */
    override val events: Flow<AudioPipelineEvent> = mutableEvents.asSharedFlow()

    /** Звук запущен. */
    private val isRunning: Boolean
        get() = mutableState.value.isRunning

    /** Запускает звук; при отказе и при отмене запуска всё занятое освобождается. */
    override suspend fun start(
        preference: AudioInputPreference,
        ownsFocus: Boolean,
    ): AudioPipelineError? {
        if (starting || isRunning) return AudioPipelineError.BUSY
        starting = true
        try {
            this.ownsFocus = ownsFocus
            return open(preference)
        } finally {
            starting = false
            // Отказ или отмена посреди запуска: фокус и маршрут возвращаются системе.
            if (!isRunning) release()
        }
    }

    /** Останавливает звук и возвращает его системе. */
    override fun stop() {
        if (!isRunning) return
        watchers?.cancel()
        watchers = null
        release()
        mutableState.value = AudioPipelineState()
        AppLog.note("звук остановлен")
    }

    /** Переключает идущий звук: ровно тот маршрут, что просили; не включился — остаётся прежний. */
    override suspend fun changeRoute(preference: AudioInputPreference): Boolean {
        if (!isRunning) return false
        // Маршрут по новому предпочтению; система могла отказать — тогда звук остаётся как есть.
        val route = router.applyExactly(preference) ?: return false
        if (!isRunning) return false
        this.preference = preference
        mutableState.value = route.toState()
        AppLog.note("звук переключён на ${route.output.kind}")
        return true
    }

    /** Шаги запуска: фокус → маршрут → слежение. Порядок «маршрут до стенда» — урок iOS. */
    private suspend fun open(wanted: AudioInputPreference): AudioPipelineError? {
        if (ownsFocus && !focus.request()) return AudioPipelineError.FOCUS_DENIED
        acquired = true
        // Включённый маршрут: гарнитура или телефон.
        val route = router.apply(wanted) ?: return AudioPipelineError.NO_OUTPUT
        preference = wanted
        mutableState.value = route.toState()
        watchers = scope.launch(dispatchers.main) {
            if (ownsFocus) launch { focus.losses.collect { interrupt(AudioInterruption.SYSTEM) } }
            launch {
                devices.changes().collectLatest {
                    delay(ROUTE_SETTLE_MILLIS)
                    reroute()
                }
            }
        }
        AppLog.note("звук запущен: выход ${route.output.kind}")
        return null
    }

    /**
     * Набор устройств изменился: если подходящий маршрут теперь другой (гарнитуру отключили или подключили),
     * разговор переходит на него. Запись и дорожка идут за устройством связи сами.
     */
    private suspend fun reroute() {
        if (!isRunning) return
        // Маршрут, который подошёл бы сейчас.
        val wanted = router.wanted(preference) ?: return
        if (wanted.output == mutableState.value.output) {
            // Выход тот же: обновляется только сведение о подключённой гарнитуре.
            mutableState.value = mutableState.value.copy(headset = wanted.headset)
            return
        }
        AppLog.note("набор звуковых устройств изменился — разговор переходит на ${wanted.output.kind}")
        // Включённый маршрут; система могла отказать — тогда разговор остаётся как есть.
        val route = router.apply(preference)
        if (route != null && isRunning) {
            mutableState.value = route.toState()
        }
    }

    /** Останавливает звук и сообщает причину движку — только если звук был запущен. */
    private fun interrupt(reason: AudioInterruption) {
        if (!isRunning) return
        AppLog.note("звук оборвался: $reason")
        stop()
        mutableEvents.tryEmit(AudioPipelineEvent.Interrupted(reason))
    }

    /** Возвращает системе маршрут и фокус; без взятого фокуса возвращать нечего. */
    private fun release() {
        if (!acquired) return
        acquired = false
        router.release()
        if (ownsFocus) focus.abandon()
    }

    /** Значения конвейера. */
    private companion object {
        /** Сколько событий ждёт медленного получателя. */
        const val EVENT_BUFFER = 16

        /** Пауза после смены набора устройств, мс: система присылает несколько уведомлений подряд. */
        const val ROUTE_SETTLE_MILLIS = 300L
    }
}
