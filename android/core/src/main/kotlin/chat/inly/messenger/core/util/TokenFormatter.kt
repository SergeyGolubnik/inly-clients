/*
 * TokenFormatter.kt
 * Inly Android · Core · Утилиты
 *
 * Что делает: переводит центы кошелька в токены и в текст «2 400 токенов» (форма слова — по числу, разряды — по языку
 * интерфейса): 1 токен = 1 цент кошелька (владелец 25.09 iOS, ADR-0014 iOS).
 * Зачем: баланс и пакеты показываются одинаково на всех экранах и как на iOS (`TokenFormatter.swift`); раньше каждый
 * экран собирал `UiText.Plural` сам и число шло без разделителя тысяч.
 * Связи: строки — `R.plurals.wallet_tokens`, разряды — GroupedNumber; читают ViewModel Настроек, разговора, покупки,
 * «Возможностей».
 */

package chat.inly.messenger.core.util

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.GroupedNumber
import chat.inly.messenger.core.l10n.UiText

/** Форматтер внутренних токенов кошелька. */
public object TokenFormatter {
    /** Центов кошелька в одном токене (сервер и база остаются в центах). */
    public const val CENTS_PER_TOKEN: Int = 1

    /** Число токенов в сумме [cents] (остаток меньше токена отбрасывается). */
    public fun tokens(cents: Int): Int = cents / CENTS_PER_TOKEN

    /** Текст «2 400 токенов» для суммы [cents]. */
    public fun text(cents: Int): UiText {
        // Токенов в сумме.
        val count = tokens(cents)
        return UiText.Plural(R.plurals.wallet_tokens, count, listOf(GroupedNumber(count.toLong())))
    }
}
