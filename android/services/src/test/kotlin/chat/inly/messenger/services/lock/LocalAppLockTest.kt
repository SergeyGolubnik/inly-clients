/*
 * LocalAppLockTest.kt
 * Inly Android · Services · Тесты · Блокировка
 *
 * Что делает: проверяет блокировку кодом: холодный старт заблокирован, верный код снимает, неверные — пауза 30 с и
 * удвоение, автоблокировка по времени в фоне, выключение стирает код, хеш вместо кода на диске.
 * Зачем: ошибка здесь — либо переписка открыта, либо владелец заперт в своём телефоне (ADR-066).
 * Связи: LocalAppLock, AppLockRecord; хранилище — в памяти.
 */

package chat.inly.messenger.services.lock

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты блокировки кодом. */
class LocalAppLockTest {
    /** Хранилище в памяти. */
    private class MemoryStore(var record: AppLockRecord = AppLockRecord()) : AppLockStore {
        override fun read(): AppLockRecord = record
        override fun write(record: AppLockRecord) {
            this.record = record
        }
    }

    /** Время на стене, мс. */
    private var wall = 1_000_000L

    /** Монотонное время, мс. */
    private var mono = 0L

    /** Блокировка над хранилищем [store]. */
    private fun lock(store: AppLockStore, dispatcher: TestDispatcher) =
        LocalAppLock(store, dispatcher, { wall }, { mono })

    @Test
    fun setPinStoresHashAndColdStartLocks() = runTest {
        // Диск.
        val store = MemoryStore()
        // Первая жизнь приложения.
        val first = lock(store, StandardTestDispatcher(testScheduler))
        assertFalse(first.locked.value)
        first.setPin("1234")
        assertTrue(first.settings.value.enabled)
        assertFalse("задание кода не блокирует", first.locked.value)
        assertFalse("код не хранится как есть", store.record.hash.contains("1234"))
        assertTrue(store.record.salt.isNotEmpty())
        // Холодный старт.
        val second = lock(store, StandardTestDispatcher(testScheduler))
        assertTrue(second.locked.value)
        assertEquals(PinCheck.Ok, second.check("1234"))
        assertFalse(second.locked.value)
    }

    @Test
    fun wrongPinsPauseAndDouble() = runTest {
        // Диск.
        val store = MemoryStore()
        lock(store, StandardTestDispatcher(testScheduler)).setPin("1234")
        // Холодный старт.
        val app = lock(store, StandardTestDispatcher(testScheduler))
        repeat(4) { assertEquals(PinCheck.Wrong(4 - it), app.check("0000")) }
        assertEquals(PinCheck.Paused(wall + 30_000), app.check("0000"))
        assertEquals("на паузе верный код не принимается", PinCheck.Paused(wall + 30_000), app.check("1234"))
        assertTrue(app.locked.value)
        wall += 30_000
        assertNull(app.pausedUntil())
        assertEquals(PinCheck.Paused(wall + 60_000), app.check("0000"))
        wall += 60_000
        assertEquals(PinCheck.Ok, app.check("1234"))
        assertEquals(0, store.record.failures)
    }

    @Test
    fun pauseIsCappedAtFiveMinutes() = runTest {
        // Диск: уже 12 неверных.
        val store = MemoryStore()
        lock(store, StandardTestDispatcher(testScheduler)).setPin("1234")
        store.record = store.record.copy(failures = 12)
        // Холодный старт.
        val app = lock(store, StandardTestDispatcher(testScheduler))
        assertEquals(PinCheck.Paused(wall + 300_000), app.check("0000"))
    }

    @Test
    fun autoLockAfterTimeoutInBackground() = runTest {
        // Диск.
        val store = MemoryStore()
        // Приложение.
        val app = lock(store, StandardTestDispatcher(testScheduler))
        app.setPin("1234")
        app.movedToBackground()
        mono += 59_000
        app.movedToForeground()
        assertFalse("меньше минуты — не блокируется", app.locked.value)
        app.movedToBackground()
        mono += 60_000
        app.movedToForeground()
        assertTrue(app.locked.value)
        app.unlockWithBiometric()
        app.setTimeout(AppLockTimeout.IMMEDIATE)
        app.movedToBackground()
        app.movedToForeground()
        assertTrue("«сразу» — блокируется на любом уходе", app.locked.value)
    }

    @Test
    fun disableClearsPinAndUnlocks() = runTest {
        // Диск.
        val store = MemoryStore()
        lock(store, StandardTestDispatcher(testScheduler)).setPin("1234")
        // Холодный старт.
        val app = lock(store, StandardTestDispatcher(testScheduler))
        app.setBiometric(true)
        app.disable()
        assertFalse(app.locked.value)
        assertFalse(app.settings.value.enabled)
        assertFalse(app.settings.value.biometric)
        assertEquals("", store.record.hash)
        app.setBiometric(true)
        assertFalse("биометрия без кода не включается", app.settings.value.biometric)
    }
}
