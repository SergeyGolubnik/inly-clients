/*
 * ScriptDirectionTest.kt
 * Inly Android · Core · Тесты · Утилиты
 *
 * Что делает: проверяет направление письма по первой букве: иврит и арабский — справа налево, остальное — слева
 * направо.
 * Зачем: реплика переводчика на другом письме, чем интерфейс, должна выравниваться по своему письму (iOS-тесты
 * ScriptDirection).
 * Связи: проверяет ScriptDirection.
 */

package chat.inly.messenger.core.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты направления письма. */
class ScriptDirectionTest {
    /** Арабская и ивритская реплики пишутся справа налево. */
    @Test
    fun arabicAndHebrewAreRightToLeft() {
        // Дано: реплики на арабском и иврите.
        // Когда/тогда: оба пишутся справа налево.
        assertTrue(ScriptDirection.isRightToLeft("مرحبا، كيف حالك؟"))
        assertTrue(ScriptDirection.isRightToLeft("שלום, מה שלומך?"))
    }

    /** Латиница, кириллица, китайский и японский пишутся слева направо. */
    @Test
    fun otherScriptsAreLeftToRight() {
        // Дано: реплики на других письмах.
        // Когда/тогда: все слева направо.
        assertFalse(ScriptDirection.isRightToLeft("Hello"))
        assertFalse(ScriptDirection.isRightToLeft("Привет"))
        assertFalse(ScriptDirection.isRightToLeft("你好"))
        assertFalse(ScriptDirection.isRightToLeft("こんにちは"))
    }

    /** Цифры и знаки перед первой буквой направление не задают. */
    @Test
    fun digitsAndMarksDoNotDecide() {
        // Дано: реплики с цифрами и знаками впереди.
        // Когда/тогда: решает первая буква.
        assertTrue(ScriptDirection.isRightToLeft("12:30 — مرحبا"))
        assertFalse(ScriptDirection.isRightToLeft("1) Hello — שלום"))
    }

    /** Пустой текст и текст без букв — слева направо. */
    @Test
    fun noLettersMeansLeftToRight() {
        // Дано: пустая строка и строка без букв.
        // Когда/тогда: слева направо.
        assertFalse(ScriptDirection.isRightToLeft(""))
        assertFalse(ScriptDirection.isRightToLeft("123 …"))
    }
}
