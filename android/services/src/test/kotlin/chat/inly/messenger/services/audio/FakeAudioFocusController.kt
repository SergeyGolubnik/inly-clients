/*
 * FakeAudioFocusController.kt
 * Inly Android · Services · Тесты · Звук
 *
 * Что делает: заменяет фокус звука в тестах: отвечает на просьбу заданным образом, считает просьбы и возвраты
 * и «теряет» фокус по команде теста.
 * Зачем: реакция конвейера на звонок и на отказ системы проверяется без AudioManager.
 * Связи: подменяет AudioFocusController; боевая реализация — AndroidAudioFocusController.
 */

package chat.inly.messenger.services.audio

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Фокус звука в памяти.
 *
 * @property grants ответ на просьбу о фокусе: `false` — «идёт звонок».
 */
internal class FakeAudioFocusController(var grants: Boolean = true) : AudioFocusController {
    /** Потери фокуса, которые присылает тест. */
    private val lossFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Сколько раз фокус просили. */
    var requestCount = 0
        private set

    /** Сколько раз фокус возвращали. */
    var abandonCount = 0
        private set

    /** Потери фокуса. */
    override val losses: Flow<Unit> = lossFlow

    /** Считает просьбу и отвечает заданным образом. */
    override fun request(): Boolean {
        requestCount += 1
        return grants
    }

    /** Считает возврат фокуса. */
    override fun abandon() {
        abandonCount += 1
    }

    /** «Система» забрала фокус: звонок или другое приложение. */
    fun lose() {
        lossFlow.tryEmit(Unit)
    }
}
