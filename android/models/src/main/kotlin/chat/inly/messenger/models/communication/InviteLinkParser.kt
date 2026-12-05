/*
 * InviteLinkParser.kt
 * Inly Android · Models · Общение
 *
 * Что делает: узнаёт код приглашения в ссылке `https://inly.chat/c/<код>`, в запасной схеме `inly://c/<код>`
 * и в ручном вводе «XXXX-XXXX»; код ссылки группы — в `https://inly.chat/g/<код>` и `inly://g/<код>`; код приводится
 * как на сервере (`backend/lib/invite-code.mjs`: base32 Крокфорда,
 * 8 символов, O → 0, I и L → 1, регистр и дефис не важны).
 * Зачем: одна ссылка — страница в браузере и вход в приложение; звонок это или приглашение, приложение узнаёт у
 * сервера. QR, ссылка и ручной ввод проходят через один разбор.
 * Связи: MainActivity (интент VIEW), экран приглашения (QR и ручной ввод), CommunicationService. Аналог на iOS —
 * InviteLinkParser.swift.
 */

package chat.inly.messenger.models.communication

/** Разбор кодов и ссылок приглашений. */
public object InviteLinkParser {
    /** Схема запасной ссылки. */
    public const val APP_SCHEME: String = "inly"

    /** Первый сегмент пути (или хост запасной схемы): `/c/<код>`. */
    public const val PATH_PREFIX: String = "c"

    /** Первый сегмент пути ссылки группы (или хост запасной схемы): `/g/<код>`. */
    public const val GROUP_PATH_PREFIX: String = "g"

    /** Длина кода без дефиса. */
    public const val CODE_LENGTH: Int = 8

    /** Хосты ссылок `https` (ADR-0029 iOS: «Общение» только на основном хосте). */
    private val hosts = setOf("inly.chat", "www.inly.chat")

    /** Допустимые символы кода: base32 Крокфорда без I, L, O, U. */
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    /**
     * Код по частям адреса: [scheme], [host] и сегменты пути [pathSegments] без пустых; `null` — это не ссылка
     * приглашения. Для `inly://c/<код>` хост — `c`, код — первый сегмент; для `https` — `/c/<код>` ровно.
     */
    public fun codeFromUri(scheme: String?, host: String?, pathSegments: List<String>): String? {
        // Схема и хост в нижнем регистре.
        val lowerScheme = scheme?.lowercase()
        val lowerHost = host?.lowercase()
        return when {
            lowerScheme == APP_SCHEME && lowerHost == PATH_PREFIX -> pathSegments.singleOrNull()?.let(::normalize)
            lowerScheme == "https" && lowerHost in hosts && pathSegments.size == 2 &&
                pathSegments[0].equals(PATH_PREFIX, ignoreCase = true) -> normalize(pathSegments[1])
            else -> null
        }
    }

    /**
     * Код ссылки группы по частям адреса: [scheme], [host] и сегменты пути [pathSegments] без пустых; `null` — это не
     * ссылка группы. Для `inly://g/<код>` хост — `g`, код — первый сегмент; для `https` — `/g/<код>` ровно.
     */
    public fun groupCodeFromUri(scheme: String?, host: String?, pathSegments: List<String>): String? {
        // Схема и хост в нижнем регистре.
        val lowerScheme = scheme?.lowercase()
        val lowerHost = host?.lowercase()
        return when {
            lowerScheme == APP_SCHEME && lowerHost == GROUP_PATH_PREFIX ->
                pathSegments.singleOrNull()?.let(::normalize)
            lowerScheme == "https" && lowerHost in hosts && pathSegments.size == 2 &&
                pathSegments[0].equals(GROUP_PATH_PREFIX, ignoreCase = true) -> normalize(pathSegments[1])
            else -> null
        }
    }

    /**
     * Код по тексту, прочитанному из QR или введённому руками: ссылка (`https` или `inly`) либо сам код. Всё
     * остальное — `null`.
     */
    public fun codeFromText(text: String): String? {
        // Текст без пробелов по краям.
        val trimmed = text.trim()
        // Номер символа «://»: ссылка с схемой.
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd <= 0) return normalize(trimmed)
        // Схема, остаток после неё и разбор остатка на хост и путь без запроса и якоря.
        val scheme = trimmed.substring(0, schemeEnd)
        val rest = trimmed.substring(schemeEnd + SCHEME_SEPARATOR_LENGTH).substringBefore('?').substringBefore('#')
        val host = rest.substringBefore('/')
        val segments = rest.substringAfter('/', missingDelimiterValue = "").split('/').filter(String::isNotEmpty)
        return codeFromUri(scheme, host, segments)
    }

    /**
     * Приводит [value] к коду: без пробелов и дефисов, прописными, `O` → `0`, `I` и `L` → `1`. Не 8 символов или
     * чужой символ — `null`.
     */
    public fun normalize(value: String): String? {
        // Очищенный ввод.
        val mapped = value.uppercase()
            .filterNot { it.isWhitespace() || it == '-' }
            .map { char ->
                when (char) {
                    'O' -> '0'
                    'I', 'L' -> '1'
                    else -> char
                }
            }
            .joinToString(separator = "")
        if (mapped.length != CODE_LENGTH || mapped.any { it !in ALPHABET }) return null
        return mapped
    }

    /** Код для глаз «XXXX-XXXX»; код другой длины возвращается как есть. */
    public fun display(code: String): String {
        if (code.length != CODE_LENGTH) return code
        return "${code.take(CODE_LENGTH / 2)}-${code.takeLast(CODE_LENGTH / 2)}"
    }

    /** Длина разделителя «://». */
    private const val SCHEME_SEPARATOR_LENGTH = 3
}
