/*
 * UiTextTest.kt
 * Inly Android · Core · Тесты строк
 *
 * Что делает: проверяет, что UiText сравнивается по содержимому и правильно собирает аргументы.
 * Зачем: UiText лежит в состоянии экранов; от равенства зависит, перерисуется ли экран, от аргументов — текст.
 * Связи: проверяет UiText. Подстановку в ресурсы проверяет тест на устройстве (нужны Resources).
 */

package chat.inly.messenger.core.l10n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Тесты описания текста интерфейса. */
class UiTextTest {
    /** Аргументы через запятую и списком дают один и тот же текст. */
    @Test
    fun varargAndListArgumentsAreEqual() {
        // Дано: один ресурс с двумя аргументами, записанный двумя способами.
        val id = 7
        val fromVararg = UiText.Res(id, "AirPods", 3)
        val fromList = UiText.Res(id, listOf("AirPods", 3))

        // Тогда: тексты равны, аргументы идут в том же порядке.
        assertEquals(fromList, fromVararg)
        assertEquals(listOf<Any>("AirPods", 3), fromVararg.args)
    }

    /** Строка без аргументов хранит пустой список, а не список из пустого массива. */
    @Test
    fun resourceWithoutArgumentsHasEmptyList() {
        // Когда: ресурс создан без аргументов.
        val text = UiText.Res(7)

        // Тогда: аргументов нет.
        assertEquals(emptyList<Any>(), text.args)
    }

    /** У формы множественного числа аргумент по умолчанию — само число. */
    @Test
    fun pluralUsesCountAsDefaultArgument() {
        // Когда: форма создана только с числом.
        val count = 45
        val text = UiText.Plural(id = 7, count = count)

        // Тогда: число подставится в строку первым аргументом.
        assertEquals(listOf<Any>(count), text.args)
    }

    /** Разные тексты не равны: экран перерисуется. */
    @Test
    fun differentTextsAreNotEqual() {
        // Дано: готовая строка и ресурс.
        val raw: UiText = UiText.Raw("AirPods Pro")
        val resource: UiText = UiText.Res(7)

        // Тогда: они различаются, а одинаковые готовые строки — равны.
        assertNotEquals(raw, resource)
        assertEquals(UiText.Raw("AirPods Pro"), raw)
    }
}
