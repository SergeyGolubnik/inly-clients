/*
 * GroupedNumber.kt
 * Inly Android · Core · Строки
 *
 * Что делает: описывает аргумент текста интерфейса — целое число, которое подставляется с разрядами по языку
 * интерфейса («49 796», «49,796», «49.796»).
 * Зачем: на iOS числа в строках форматирует `localizedStringWithFormat` с разрядами, а `String.format` Android с `%d`
 * пишет «49796» (владелец, 04.10: «числа токенов без разделителя тысяч»). Шаблоны ресурсов общие с iOS и остаются
 * с `%1$d`: подстановка сама заменяет спецификатор на строковый.
 * Связи: подставляет UiTextResources (`formatted`); создаёт TokenFormatter.
 */

package chat.inly.messenger.core.l10n

/**
 * Целое число для подстановки в текст с разрядами по языку интерфейса.
 *
 * @property value число.
 */
public data class GroupedNumber(val value: Long)
