/*
 * PhraseCheck.kt
 * Inly Android · Services · Резервная фраза
 *
 * Что делает: итог проверки введённой резервной фразы (C-0050): верна, не 12 слов, слово не из словаря, не сходится
 * сумма.
 * Зачем: экран ввода показывает ошибку сразу, на сервер уходит только верная фраза.
 * Связи: создаёт RecoveryPhrase.check; верную принимает RecoveryService.recover. Аналог на iOS — PhraseCheck в
 * RecoveryPhrase.swift.
 */

package chat.inly.messenger.services.recovery

/** Итог проверки введённой фразы. */
public sealed interface PhraseCheck {
    /**
     * Фраза верна.
     *
     * @property entropy 128 бит фразы — только внутри сервисов.
     */
    public class Valid internal constructor(internal val entropy: ByteArray) : PhraseCheck

    /**
     * Слов не 12.
     *
     * @property count сколько слов введено.
     */
    public data class WrongCount(val count: Int) : PhraseCheck

    /**
     * Слова нет в словаре.
     *
     * @property index номер слова, с 0.
     */
    public data class UnknownWord(val index: Int) : PhraseCheck

    /** Все слова из словаря, но контрольная сумма не сходится (опечатка в слове или порядке). */
    public data object BadChecksum : PhraseCheck
}
