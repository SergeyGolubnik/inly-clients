/*
 * LiveKitOffers.kt
 * Inly Android · Приложение · Групповые звонки
 *
 * Что делает: объединяет запросы offer, пока не закончилась пауза LiveKit.
 * Зачем: после установки локального SDP отмена из-за нового запроса оставит SFU без offer (ERR-0312).
 * Связи: только PeerConnectionTransport.negotiate в LiveKit 2.32.0, см. LiveKitOfferPatch.
 */
@file:JvmName("LiveKitOffers")

package chat.inly.messenger.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import java.util.concurrent.atomic.AtomicReference

/** Сигнатура CoroutineUtilKt.debounce. Время, scope и само согласование передаёт SDK. */
internal fun <T> debounceOffer(
    waitMs: Long,
    scope: CoroutineScope,
    negotiate: suspend (T) -> Unit,
): (T) -> Unit {
    // Только ожидающий таймер можно заменить. Начатый offer остаётся дочерней задачей транспорта.
    val waiting = AtomicReference<Job?>()
    return { constraints ->
        // Сначала зарегистрировать, потом запустить, даже при немедленном выполнении диспетчером.
        val next = scope.async(start = CoroutineStart.LAZY) {
            delay(waitMs)
            // Либо новый запрос уже забрал таймер, либо отменить эту операцию может только закрытие.
            if (waiting.compareAndSet(coroutineContext.job, null)) {
                negotiate(constraints)
            }
        }
        waiting.getAndSet(next)?.cancel()
        next.start()
    }
}
