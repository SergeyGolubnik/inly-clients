/*
 * GroupCallSubscription.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: разделяет начальное согласование приёма и публикацию микрофона.
 * Зачем: при одновременном согласовании LiveKit мог оставить обе стороны без RTP.
 * Связи: GroupCallManager, ADR-092, ERR-0258.
 */

package chat.inly.messenger.services.groupcall

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.withTimeoutOrNull

/** Не задерживаем свой микрофон надолго при недоступной чужой дорожке. */
private const val INITIAL_AUDIO_WAIT_MS = 500L

/** Ждём появления дорожки в SDK, не ждём ключа, речи или включения чужого микрофона. */
internal suspend fun awaitInitialAudio(events: SharedFlow<Any>, pending: () -> Boolean) {
    if (!pending()) return
    withTimeoutOrNull(INITIAL_AUDIO_WAIT_MS) {
        // Повторная проверка после подписки закрывает гонку с уже пришедшим TrackSubscribed.
        events.onSubscription { emit(Unit) }.first { !pending() }
    }
}
