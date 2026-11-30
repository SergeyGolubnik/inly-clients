/*
 * UiText.kt
 * Inly Android · Core · Строки
 *
 * Что делает: описывает текст интерфейса, не доставая саму строку: ресурс, форма множественного числа или готовая
 * строка.
 * Зачем: ViewModel и сервисы не знают про Context и язык; строку достаёт экран в момент показа, поэтому смена языка
 * приложения не требует пересоздавать состояние (.tech/conventions.md §7).
 * Связи: создают Display-файлы фич и ViewModel; в строку превращают UiText.asString (Resources) и UiText.resolve()
 * в :designsystem.
 */

package chat.inly.messenger.core.l10n

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

/** Текст интерфейса до превращения в строку. */
public sealed interface UiText {
    /**
     * Строка из ресурсов с позиционными аргументами (`%1$s`, `%2$d`).
     *
     * @property id идентификатор строки.
     * @property args аргументы по порядку; аргумент-`UiText` превращается в строку перед подстановкой.
     */
    public data class Res(@StringRes val id: Int, val args: List<Any>) : UiText {
        /** Строка с аргументами списком через запятую: `UiText.Res(R.string.key, name, count)`. */
        public constructor(@StringRes id: Int, vararg args: Any) : this(id, args.toList())
    }

    /**
     * Форма множественного числа из `<plurals>`.
     *
     * @property id идентификатор набора форм.
     * @property count число, по которому выбирается форма.
     * @property args аргументы строки; по умолчанию — само число (`%1$d токенов`).
     */
    public data class Plural(
        @PluralsRes val id: Int,
        val count: Int,
        val args: List<Any> = listOf(count),
    ) : UiText

    /**
     * Готовая строка: имя устройства, текст от сервера, имя собственное. Литералом в коде не пишется (правило R4).
     *
     * @property value строка как есть.
     */
    public data class Raw(val value: String) : UiText
}
