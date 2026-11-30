/*
 * FormatTemplateTest.kt
 * Inly Android · Core · Тесты строк
 *
 * Что делает: проверяет подстановку аргументов в шаблон: число GroupedNumber — с разрядами по языку, обычные числа и
 * строки — как раньше.
 * Зачем: на iOS «2 400 токенов», на Android до 04.10 было «2400» (владелец: «числа токенов без разделителя тысяч»).
 * Связи: проверяет formatTemplate (UiTextResources); шаблоны — как в `plurals.xml` (`%1$d`).
 */

package chat.inly.messenger.core.l10n

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/** Тесты подстановки аргументов. */
class FormatTemplateTest {
    /** Русский: разряды через неразрывный пробел; английский — через запятую; немецкий — через точку. */
    @Test
    fun groupedNumberUsesLocaleSeparator() {
        // Тогда: шаблон с `%1$d` получает число с разрядами языка.
        assertEquals("49 796 токенов", formatTemplate("%1\$d токенов", listOf(GroupedNumber(49_796)), RU))
        assertEquals("1,100 tokens", formatTemplate("%1\$d tokens", listOf(GroupedNumber(1_100)), Locale.ENGLISH))
        assertEquals("49.796 Token", formatTemplate("%1\$d Token", listOf(GroupedNumber(49_796)), Locale.GERMAN))
    }

    /** Число без разрядов (`Int`) и строка подставляются как прежде; меньше тысячи разрядов нет. */
    @Test
    fun plainArgumentsUnchanged() {
        // Тогда: обычное число без разрядов, короткое число с разрядами — как есть.
        assertEquals("код 404, AirPods", formatTemplate("код %1\$d, %2\$s", listOf(404, "AirPods"), RU))
        assertEquals("45 токенов", formatTemplate("%1\$d токенов", listOf(GroupedNumber(45)), RU))
    }

    /** Единственный непозиционный `%d` тоже получает разряды. */
    @Test
    fun singleNonPositionalSpecifier() {
        // Тогда: `%d` заменён строкой с разрядами.
        assertEquals("2 400", formatTemplate("%d", listOf(GroupedNumber(2_400)), RU))
    }

    /** Языки тестов. */
    private companion object {
        /** Русский. */
        val RU: Locale = Locale.forLanguageTag("ru")
    }
}
