/*
 * FakeAudioPipeline.kt
 * Inly Android · Services · Тесты · Звук
 *
 * Что делает: изображает звук разговора в памяти: запуск с заданным итогом, маршрут, остановка и события по команде
 * теста.
 * Зачем: движок звонка проверяется без микрофона и динамика; тест видит каждое обращение к звуку.
 * Связи: подменяет AudioPipeline (боевой — LiveAudioPipeline); пользуются тесты движка звонка.
 */

package chat.inly.messenger.services.audio

import chat.inly.messenger.services.audio.route.AudioHeadset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Звук разговора в памяти.
 *
 * @property startError итог запуска; `null` — звук запускается.
 * @property headset гарнитура, которую «увидит» запуск; `null` — разговор через телефон.
 */
internal class FakeAudioPipeline(
    var startError: AudioPipelineError? = null,
    var headset: AudioHeadset? = null,
) : AudioPipeline {
    /** Отказ только первого запуска; потом звук запускается (если не задан [startError]). */
    var startErrorOnce: AudioPipelineError? = null

    /** Изменяемое состояние; тест может задать его напрямую. */
    val mutableState = MutableStateFlow(AudioPipelineState())

    /** Поток событий звука. */
    private val eventFlow = MutableSharedFlow<AudioPipelineEvent>(extraBufferCapacity = BUFFER)

    /** Сколько раз звук запускали. */
    var startCount = 0
        private set

    /** С какими предпочтениями запускался звук, по порядку. */
    val preferences = mutableListOf<AudioInputPreference>()

    /** Брал ли каждый запуск фокус сам, по порядку. */
    val focusOwnership = mutableListOf<Boolean>()

    /** Сколько раз звук останавливали. */
    var stopCount = 0
        private set

    /** Состояние звука. */
    override val state: StateFlow<AudioPipelineState> = mutableState

    /** События звука. */
    override val events: Flow<AudioPipelineEvent> = eventFlow

    /** Запускает «звук» или отдаёт заданную ошибку. */
    override suspend fun start(
        preference: AudioInputPreference,
        ownsFocus: Boolean,
    ): AudioPipelineError? {
        startCount += 1
        preferences += preference
        focusOwnership += ownsFocus
        // Ошибка этого запуска: разовая отказывает один раз.
        val error = startErrorOnce ?: startError
        startErrorOnce = null
        if (error == null) {
            mutableState.value = AudioPipelineState(isRunning = true, input = headset?.input, headset = headset)
        }
        return error
    }

    /** Останавливает «звук». */
    override fun stop() {
        stopCount += 1
        mutableState.value = AudioPipelineState()
    }

    /** Предпочтения, с которыми переключали маршрут, по порядку. */
    val routeChanges = mutableListOf<AudioInputPreference>()

    /** Итог переключения маршрута; тест может сделать его отказом. */
    var changeRouteResult = true

    /** Запоминает просьбу о маршруте. */
    override suspend fun changeRoute(preference: AudioInputPreference): Boolean {
        routeChanges += preference
        return changeRouteResult && mutableState.value.isRunning
    }

    /** Событие звука от «системы». */
    fun emit(event: AudioPipelineEvent) {
        eventFlow.tryEmit(event)
    }

    /** Размеры очередей фейка. */
    private companion object {
        /** Сколько событий держит поток без получателя. */
        const val BUFFER = 16
    }
}
