/*
 * InternationalPhoneTest.kt
 * Inly Android · Core · Тесты · Утилиты
 *
 * Что делает: проверяет приведение номера к международному виду: «+», «00», местный префикс, «810», код страны
 * без «+», неизвестная страна и неверная длина.
 * Зачем: WhatsApp и Telegram открывают чат по международному номеру; кейсы — InternationalPhoneTests iOS.
 * Связи: проверяет InternationalPhone.
 */

package chat.inly.messenger.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Тесты международного номера. */
class InternationalPhoneTest {
    /** Номер с «+» и «00» — как есть, без знаков. */
    @Test
    fun plusAndDoubleZero() {
        // Тогда: страна не нужна.
        assertEquals("79001234567", InternationalPhone.digits("+7 (900) 123-45-67", region = null))
        assertEquals("4915112345678", InternationalPhone.digits("0049 151 12345678", region = null))
    }

    /** Местные номера России: «8», «810», код страны без «+», без префикса. */
    @Test
    fun russianLocalNumbers() {
        // Тогда: всё становится «7…».
        assertEquals("79001234567", InternationalPhone.digits("8 900 123 45 67", "RU"))
        assertEquals("4915112345678", InternationalPhone.digits("810 49 151 12345678", "ru"))
        assertEquals("79001234567", InternationalPhone.digits("79001234567", "RU"))
        assertEquals("79001234567", InternationalPhone.digits("900 123 45 67", "RU"))
    }

    /** Неизвестная страна, пустой номер и неверная длина — нет номера. */
    @Test
    fun unknownOrBroken() {
        // Тогда: получателя не подставить.
        assertNull(InternationalPhone.digits("8 900 123 45 67", "ZZ"))
        assertNull(InternationalPhone.digits("8 900 123 45 67", null))
        assertNull(InternationalPhone.digits("  ", "RU"))
        assertNull(InternationalPhone.digits(null, "RU"))
        assertNull(InternationalPhone.digits("8 900 12", "RU"))
    }
}
