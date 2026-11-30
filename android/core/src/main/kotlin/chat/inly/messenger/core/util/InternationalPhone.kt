/*
 * InternationalPhone.kt
 * Inly Android · Core · Утилиты
 *
 * Что делает: приводит номер из контактов к международному виду (только цифры с кодом страны): «+7 900 …»,
 * «8 900 …» в России, «0049…» — всё становится «7900…», «49…».
 * Зачем: WhatsApp и Telegram открывают чат по международному номеру; местный номер без кода страны откроет чужой
 * чат или ничего — тогда черновик уходит без получателя. Таблица правил — та же, что на iOS.
 * Связи: читает AndroidActionPerformer (:services) при сборке ссылки черновика.
 * Аналог на iOS — InternationalPhone.swift.
 */

package chat.inly.messenger.core.util

/** Номер телефона в международном виде. */
public object InternationalPhone {
    /** Самый короткий международный номер, цифр. */
    private const val MIN_INTERNATIONAL = 8

    /** Самый длинный международный номер, цифр (E.164). */
    private const val MAX_INTERNATIONAL = 15

    /** Префикс выхода на международную линию в Европе: «00». */
    private const val EXIT_PREFIX = "00"

    /** Префикс выхода на международную линию в России и Казахстане: «810». */
    private const val EXIT_PREFIX_EAST = "810"

    /**
     * Правила стран: код, местный префикс (`null` — его нет) и длина национального номера, как на iOS.
     */
    @Suppress("MagicNumber") // таблица длин номеров: числа и есть данные
    private val RULES: Map<String, Rule> = mapOf(
        "RU" to Rule("7", "8", 10..10), "KZ" to Rule("7", "8", 10..10), "BY" to Rule("375", "80", 9..9),
        "UA" to Rule("380", "0", 9..9), "MD" to Rule("373", "0", 8..8), "GE" to Rule("995", "0", 9..9),
        "AM" to Rule("374", "0", 8..8), "AZ" to Rule("994", "0", 9..9), "KG" to Rule("996", "0", 9..9),
        "UZ" to Rule("998", null, 9..9), "US" to Rule("1", null, 10..10), "CA" to Rule("1", null, 10..10),
        "GB" to Rule("44", "0", 9..10), "IE" to Rule("353", "0", 7..9), "DE" to Rule("49", "0", 6..11),
        "AT" to Rule("43", "0", 6..12), "CH" to Rule("41", "0", 9..9), "FR" to Rule("33", "0", 9..9),
        "BE" to Rule("32", "0", 8..9), "NL" to Rule("31", "0", 9..9), "ES" to Rule("34", null, 9..9),
        "PT" to Rule("351", null, 9..9), "IT" to Rule("39", null, 6..11), "PL" to Rule("48", null, 9..9),
        "CZ" to Rule("420", null, 9..9), "SI" to Rule("386", "0", 8..8), "HR" to Rule("385", "0", 8..9),
        "RS" to Rule("381", "0", 8..9), "ME" to Rule("382", "0", 8..8), "GR" to Rule("30", null, 10..10),
        "CY" to Rule("357", null, 8..8), "TR" to Rule("90", "0", 10..10), "IL" to Rule("972", "0", 8..9),
        "AE" to Rule("971", "0", 8..9), "LV" to Rule("371", null, 8..8), "LT" to Rule("370", "8", 8..8),
        "EE" to Rule("372", null, 7..8), "FI" to Rule("358", "0", 5..11), "SE" to Rule("46", "0", 7..9),
        "NO" to Rule("47", null, 8..8), "DK" to Rule("45", null, 8..8), "TH" to Rule("66", "0", 8..9),
    )

    /**
     * Международные цифры номера [raw] для страны [region] (ISO 3166); `null` — номер пустой, страна неизвестна или
     * длина не сходится.
     */
    public fun digits(raw: String?, region: String?): String? {
        // Номер без пробелов по краям.
        val trimmed = raw?.trim().orEmpty()
        // Только цифры ASCII.
        val digits = trimmed.filter { char -> char in '0'..'9' }
        return when {
            digits.isEmpty() -> null
            trimmed.startsWith("+") -> international(digits)
            digits.startsWith(EXIT_PREFIX) -> international(digits.drop(EXIT_PREFIX.length))
            else -> region?.uppercase()?.let(RULES::get)?.let { rule -> national(digits, rule) }
        }
    }

    /** Местный номер [digits] по правилу страны [rule]. */
    private fun national(digits: String, rule: Rule): String? = when {
        rule.trunk?.startsWith("8") == true && digits.startsWith(EXIT_PREFIX_EAST) ->
            international(digits.drop(EXIT_PREFIX_EAST.length))
        digits.startsWith(rule.code) && digits.length > rule.lengths.last &&
            digits.length - rule.code.length in rule.lengths -> international(digits)
        rule.trunk != null && digits.startsWith(rule.trunk) && digits.length - rule.trunk.length in rule.lengths ->
            international(rule.code + digits.drop(rule.trunk.length))
        digits.length in rule.lengths -> international(rule.code + digits)
        else -> null
    }

    /** [digits], если длина годится для международного номера; иначе `null`. */
    private fun international(digits: String): String? =
        digits.takeIf { value -> value.length in MIN_INTERNATIONAL..MAX_INTERNATIONAL }

    /**
     * Правило страны.
     *
     * @property code код страны.
     * @property trunk местный префикс («8», «0»); `null` — нет.
     * @property lengths длина национального номера.
     */
    private data class Rule(val code: String, val trunk: String?, val lengths: IntRange)
}
