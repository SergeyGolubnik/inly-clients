/*
 * GroupCallSubscriptionTest.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: проверяет порядок входа в разговор на виртуальных часах.
 * Зачем: не терять раннюю подписку и не блокировать публикацию при отказе SDK.
 * Связи: GroupCallSubscription, ERR-0258.
 */

package chat.inly.messenger.services.groupcall

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** События побуждают перепроверить состав дорожек, сами по себе они ничего не разрешают. */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupCallSubscriptionTest {
    /** Сигналы комнаты без повтора для новых слушателей, как в SDK. */
    private val events = MutableSharedFlow<Unit>()

    /** Первый участник и уже готовая подписка не задерживают вход. */
    @Test
    fun noPendingAudioReturnsImmediately() = runTest {
        awaitInitialAudio(events) { false }
        assertEquals(0L, currentTime)
        assertEquals(0, events.subscriptionCount.value)
    }

    /** Дорожка появилась между проверкой и регистрацией наблюдателя, повторного события не будет. */
    @Test
    fun subscriptionAlreadyCompletedWhenCollectorStarts() = runTest {
        awaitInitialAudio(events) { events.subscriptionCount.value == 0 }
        assertEquals(0L, currentTime)
    }

    /** Стороннее событие не открывает публикацию. Подписка или уход собеседника снимают ожидание. */
    @Test
    fun waitsOnlyWhilePublicationIsPending() = runTest {
        // Отражает наличие объявленного микрофона без дорожки.
        var pending = true
        // Наблюдатель входа в комнату.
        val entry = launch { awaitInitialAudio(events) { pending } }
        runCurrent()
        advanceTimeBy(40)
        events.emit(Unit)
        runCurrent()
        assertTrue(entry.isActive)
        pending = false
        events.emit(Unit)
        entry.join()
        assertEquals(40L, currentTime)
        assertEquals(0, events.subscriptionCount.value)
    }

    /** Зависший SDK не блокирует собственный микрофон бессрочно. */
    @Test
    fun stalledSubscriptionIsBounded() = runTest {
        awaitInitialAudio(events) { true }
        assertEquals(500L, currentTime)
        assertEquals(0, events.subscriptionCount.value)
    }

    /** Отзыв подключения не должен превращаться в успешное окончание ожидания. */
    @Test
    fun cancellationStopsEntry() = runTest {
        // Следующий шаг моделирует начало сверки Inly.
        var continued = false
        // Родитель отменяет эту попытку при отзыве.
        val entry = launch {
            awaitInitialAudio(events) { true }
            continued = true
        }
        runCurrent()
        entry.cancel()
        entry.join()
        assertFalse(continued)
        assertEquals(0, events.subscriptionCount.value)
    }
}
