/*
 * LiveKitOffersTest.kt
 * Inly Android · Приложение · Тесты согласования
 *
 * Что делает: проверяет замену таймера и отмену при закрытии транспорта (C-0110).
 * Зачем: повторный запрос во время установки SDP не должен прервать отправку текущего offer.
 * Связи: LiveKitOffers, виртуальные часы kotlinx.coroutines.test.
 */
package chat.inly.messenger.app

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ожидание, повтор и закрытие в одном диспетчере с виртуальными часами. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveKitOffersTest {
    /** До начала работы каждый запрос заново отсчитывает паузу, в том числе с null. */
    @Test
    fun onlyLastConstraintsSurviveTheWait() = runTest {
        // Номера или параметры фактически отправленных предложений.
        val sent = mutableListOf<Int?>()
        // Тот же интервал, что у PeerConnectionTransport.
        val request = debounceOffer<Int?>(20, this) { sent.add(it) }
        request(1)
        advanceTimeBy(19)
        request(null)
        advanceTimeBy(20)
        assertTrue(sent.isEmpty())
        runCurrent()
        assertEquals(listOf<Int?>(null), sent)
    }

    /** Пока WebRTC применяет первое описание, SDK ставит следующий запрос за своим mutex. */
    @Test
    fun repeatDuringSetLocalDescriptionPreservesActiveAndLatestRequest() = runTest {
        // Взаимное исключение, как у offerLock в SDK.
        val lock = Mutex()
        // Управляем завершением setLocalDescription.
        val applied = CompletableDeferred<Unit>()
        // Номера или параметры фактически отправленных предложений.
        val sent = mutableListOf<Int>()
        // Тот же интервал, что у PeerConnectionTransport.
        val request = debounceOffer<Int>(20, this) { id ->
            lock.withLock {
                applied.await()
                sent.add(id)
            }
        }
        request(2)
        advanceTimeBy(21)
        assertTrue(lock.isLocked)
        request(3)
        request(4)
        advanceTimeBy(21)
        applied.complete(Unit)
        runCurrent()
        assertEquals(listOf(2, 4), sent)
    }

    /** Закрытие транспорта отменяет операцию и таймер. После закрытия ничего не стартует. */
    @Test
    fun closeCancelsWaitingActiveAndSubsequentRequests() = runTest {
        // Управляем завершением setLocalDescription.
        val applied = CompletableDeferred<Unit>()
        // Номера или параметры фактически отправленных предложений.
        val sent = mutableListOf<Int>()
        // Операции, успевшие пройти ожидание.
        val started = mutableListOf<Int>()
        // Тот же интервал, что у PeerConnectionTransport.
        val request = debounceOffer<Int>(20, backgroundScope) { id ->
            started.add(id)
            applied.await()
            sent.add(id)
        }
        request(1)
        advanceTimeBy(21)
        request(2)
        runCurrent()
        backgroundScope.cancel()
        applied.complete(Unit)
        request(3)
        advanceTimeBy(100)
        assertEquals(listOf(1), started)
        assertTrue(sent.isEmpty())
    }
}
