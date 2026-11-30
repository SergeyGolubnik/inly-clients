/*
 * ScriptDirection.kt
 * Inly Android · Core · Утилиты
 *
 * Что делает: определяет направление письма текста по первой букве: иврит и арабское письмо — справа налево,
 * остальные — слева направо.
 * Зачем: реплики переводчика и фраза для собеседника бывают на другом письме, чем интерфейс (арабская реплика в
 * русском интерфейсе, английская — в арабском); абзац выравнивается и ставит знаки препинания по своему письму, а не
 * по языку интерфейса (интерфейс на 21 языке).
 * Связи: InlyParagraphDirection (кит) выбирает по нему направление раскладки; строки субтитров и фраза для
 * собеседника в :features. Аналог на iOS — ScriptDirection.swift.
 */

package chat.inly.messenger.core.util

/** Направление письма текста. */
public object ScriptDirection {
    /** Диапазоны букв письма справа налево: иврит, арабское письмо с сирийским и таана, формы представления. */
    @Suppress("MagicNumber") // границы блоков Unicode: числа и есть данные
    private val RIGHT_TO_LEFT: List<IntRange> = listOf(0x0590..0x08FF, 0xFB1D..0xFDFF, 0xFE70..0xFEFF)

    /**
     * Пишется ли [text] справа налево: решает первая буква (правило Unicode P2); цифры и знаки направление не задают,
     * текст без букв — слева направо.
     */
    public fun isRightToLeft(text: String): Boolean {
        // Первая буква текста; `null` — букв нет.
        val first = text.codePoints().filter(Character::isAlphabetic).findFirst()
        if (!first.isPresent) return false
        // Код первой буквы.
        val code = first.asInt
        return RIGHT_TO_LEFT.any { code in it }
    }
}
