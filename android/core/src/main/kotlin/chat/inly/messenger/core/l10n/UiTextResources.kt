/*
 * UiTextResources.kt
 * Inly Android · Core · Строки
 *
 * Что делает: превращает UiText в строку по ресурсам Android на текущем языке; числа GroupedNumber — с разрядами.
 * Зачем: одно место подстановки аргументов для Compose (UiText.resolve в :designsystem), уведомлений и сервисов.
 * Связи: использует UiText; вызывают UiTextResolver (:designsystem) и код, у которого есть Resources.
 */

package chat.inly.messenger.core.l10n

import android.content.res.Resources
import java.text.NumberFormat
import java.util.Locale

/** Строка текста интерфейса на языке `resources`; вложенные аргументы-`UiText` раскрываются так же. */
public fun UiText.asString(resources: Resources): String = when (this) {
    is UiText.Res -> formatted(resources.getString(id), resources, args)
    is UiText.Plural -> formatted(resources.getQuantityString(id, count), resources, args)
    is UiText.Raw -> value
}

/** Подставляет аргументы в шаблон; без аргументов шаблон возвращается как есть, и знак `%` в нём не трогается. */
private fun formatted(template: String, resources: Resources, args: List<Any>): String {
    if (args.isEmpty()) return template
    // Аргументы, готовые к подстановке: вложенные тексты уже превращены в строки.
    val resolved = args.map { argument -> if (argument is UiText) argument.asString(resources) else argument }
    // Язык форматирования чисел — язык ресурсов, а не системы: приложению можно задать свой язык.
    return formatTemplate(template, resolved, resources.configuration.locales[0])
}

/**
 * Подставляет готовые аргументы [args] в [template] на языке [locale]; число [GroupedNumber] — с разрядами, как на iOS:
 * его спецификатор `%N\$d` (или единственный `%d`) становится строковым.
 */
@Suppress("SpreadOperator") // String.format принимает только vararg: список аргументов приходится распаковать
internal fun formatTemplate(template: String, args: List<Any>, locale: Locale): String {
    // Шаблон и аргументы после замены чисел с разрядами на строки.
    var pattern = template
    val values = args.mapIndexed { index, argument ->
        if (argument !is GroupedNumber) return@mapIndexed argument
        // Позиционный спецификатор этого аргумента; без позиций — единственный `%d`.
        val positional = "%${index + 1}\$d"
        pattern = when {
            positional in pattern -> pattern.replace(positional, "%${index + 1}\$s")
            args.size == 1 -> pattern.replace("%d", "%s")
            else -> pattern
        }
        NumberFormat.getIntegerInstance(locale).format(argument.value)
    }
    return String.format(locale, pattern, *values.toTypedArray())
}
