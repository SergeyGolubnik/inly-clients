/*
 * KeystoreSecureStoreTest.kt
 * Inly Android · Services · Тесты на устройстве
 *
 * Что делает: проверяет секретное хранилище на настоящем Android Keystore: запись читается обратно, на диске
 * лежит шифр, а не значение, два шифра одного значения различаются, испорченная запись сбрасывается.
 * Зачем: Keystore и шифрование юнит-тестами не проверяются; в хранилище лежат UUID устройства (ключ кошелька) и
 * токен сервера — падение или запись открытым текстом здесь недопустимы.
 * Связи: проверяет KeystoreSecureStore; запуск — ./gradlew :services:connectedDebugAndroidTest (эмулятор подходит).
 */

package chat.inly.messenger.services.storage

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import chat.inly.messenger.core.constants.StorageKeys
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Тест секретного хранилища на устройстве. */
@RunWith(AndroidJUnit4::class)
class KeystoreSecureStoreTest {
    /** Контекст тестового приложения. */
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    /** Хранилище под проверкой. */
    private val store = KeystoreSecureStore(context)

    /** Убирает записи теста, чтобы прогоны не влияли друг на друга. */
    @After
    fun clear() {
        store.set(KEY, null)
        store.set(OTHER_KEY, null)
    }

    /** Значение читается обратно — в том числе новым экземпляром хранилища (перезапуск приложения). */
    @Test
    fun valueRoundTripsAcrossInstances() {
        // Когда: значение записано.
        store.set(KEY, VALUE)

        // Тогда: его читают и этот экземпляр, и новый.
        assertEquals(VALUE, store.get(KEY))
        assertEquals(VALUE, KeystoreSecureStore(context).get(KEY))
    }

    /** На диске лежит шифр: значения в файле нет, а два шифра одного значения различаются (свой вектор у каждого). */
    @Test
    fun valueIsEncryptedOnDisk() {
        // Когда: одно значение записано под двумя ключами.
        store.set(KEY, VALUE)
        store.set(OTHER_KEY, VALUE)

        // Тогда: в файле — не значение, и записи не совпадают.
        val raw = rawPreferences()
        assertFalse(checkNotNull(raw.getString(KEY, null)).contains(VALUE))
        assertNotEquals(raw.getString(KEY, null), raw.getString(OTHER_KEY, null))
    }

    /** `null` удаляет запись; отсутствующий ключ читается как `null`. */
    @Test
    fun nullRemovesValue() {
        // Дано: запись есть.
        store.set(KEY, VALUE)

        // Когда: записан null.
        store.set(KEY, null)

        // Тогда: записи нет ни в хранилище, ни в файле.
        assertNull(store.get(KEY))
        assertFalse(rawPreferences().contains(KEY))
    }

    /** Испорченная или чужая запись (перенос с другого телефона) не роняет приложение: она сбрасывается. */
    @Test
    fun corruptedValueIsDiscarded() {
        // Дано: в файле лежит не наш шифр.
        rawPreferences().edit().putString(KEY, "bm90IGEgY2lwaGVydGV4dCBhdCBhbGwgYnV0IGxvbmcgZW5vdWdo").commit()

        // Когда: значение читают.
        val value = store.get(KEY)

        // Тогда: его нет, запись удалена, следующая запись работает.
        assertNull(value)
        assertFalse(rawPreferences().contains(KEY))
        store.set(KEY, VALUE)
        assertEquals(VALUE, store.get(KEY))
    }

    /** Файл хранилища как его видит система: с зашифрованными значениями. */
    private fun rawPreferences() = context.getSharedPreferences(StorageKeys.SECURE_FILE, Context.MODE_PRIVATE)

    /** Данные теста. */
    private companion object {
        /** Ключ записи теста (не боевой). */
        const val KEY = "test.secure.value"

        /** Второй ключ записи теста. */
        const val OTHER_KEY = "test.secure.other"

        /** Значение в формате UUID устройства. */
        const val VALUE = "0b9f4c1e-7a53-4d0e-9c1f-2f6f3c8a1b77"
    }
}
