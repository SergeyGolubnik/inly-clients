/*
 * LinkPreviewHtml.kt
 * Inly Android · Services · Превью ссылок
 *
 * Что делает: достаёт из заголовка HTML-страницы заголовок, описание, сайт и адрес картинки для превью ссылки
 * (`og:`, `twitter:`, `<title>`, `meta description`), раскрывает HTML-сущности, схлопывает пробелы, режет по пределам.
 * Зачем: превью строит отправитель на своём устройстве (ADR-073, protocol/e2e.md § «Превью ссылок»); правила общие
 * с iOS — векторы `protocol/vectors/link-preview/cases.json`.
 * Связи: зовёт LinkPreviewLoader; модуль общий с десктопом (без Android-импортов); аналог на iOS —
 * LinkPreviewHtml.swift.
 */

package chat.inly.messenger.services.linkpreview

import chat.inly.messenger.models.messages.LinkPreview
import java.net.URI

/**
 * Поля превью со страницы.
 *
 * @property title заголовок.
 * @property description описание.
 * @property site название сайта (или хост без `www.`).
 * @property imageUrl абсолютный адрес картинки `https://`.
 */
internal data class LinkPreviewPage(
    val title: String?,
    val description: String?,
    val site: String?,
    val imageUrl: String?,
)

/** Разбор заголовка HTML-страницы. */
internal object LinkPreviewHtml {
    private val META = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val ATTRIBUTE = Regex("([a-zA-Z_:-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+))")
    private val TITLE = Regex(
        "<title\\b[^>]*>(.*?)</title>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private const val HEX = 16
    private const val MAX_CODE_POINT = 0x10FFFF
    private val HEAD_END = Regex("</head\\s*>", RegexOption.IGNORE_CASE)
    private val ENTITY = Regex("&(#[0-9]+|#[xX][0-9a-fA-F]+|[a-zA-Z]+);")
    private val SPACES = Regex("\\s+")
    private val NAMED = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "laquo" to "«", "raquo" to "»", "mdash" to "—", "ndash" to "–", "hellip" to "…",
    )

    /** Поля превью страницы [html], загруженной по адресу [base] (после перенаправлений). */
    fun parse(html: String, base: String): LinkPreviewPage {
        val head = HEAD_END.find(html)?.let { html.substring(0, it.range.first) } ?: html
        val meta = meta(head)
        val pageTitle = TITLE.find(head)?.groupValues?.get(1)
        val title = clean(meta["og:title"] ?: meta["twitter:title"] ?: pageTitle, LinkPreview.TITLE_MAX)
        val description = clean(
            meta["og:description"] ?: meta["twitter:description"] ?: meta["description"],
            LinkPreview.DESCRIPTION_MAX,
        )
        val site = clean(meta["og:site_name"], LinkPreview.SITE_MAX) ?: host(base)
        val image = (meta["og:image"] ?: meta["twitter:image"] ?: meta["twitter:image:src"])
            ?.let { resolve(base, decode(it).trim()) }
        return LinkPreviewPage(title, description, site, image)
    }

    /** Мета-теги заголовка: `property` или `name` (в нижнем регистре) → `content`; первый выигрывает. */
    private fun meta(head: String): Map<String, String> {
        val meta = HashMap<String, String>()
        for (tag in META.findAll(head)) {
            val attributes = ATTRIBUTE.findAll(tag.value).associate { match ->
                val groups = match.groupValues
                groups[1].lowercase() to groups.drop(2).firstOrNull { it.isNotEmpty() }.orEmpty()
            }
            val key = (attributes["property"] ?: attributes["name"])?.lowercase()
            val content = attributes["content"]
            if (key != null && content != null) meta.putIfAbsent(key, content)
        }
        return meta
    }

    /** Текст поля: сущности раскрыты, пробелы схлопнуты, не длиннее [max] (обрезанное кончается «…»). */
    fun clean(raw: String?, max: Int): String? {
        val text = raw?.let { decode(it).replace(SPACES, " ").trim() }?.takeIf { it.isNotEmpty() } ?: return null
        if (text.length <= max) return text
        var cut = max - 1
        if (Character.isLowSurrogate(text[cut]) && cut > 0) cut-- // не резать символ пополам
        return text.substring(0, cut).trimEnd() + "…"
    }

    /** HTML-сущности: числовые и частые именованные; неизвестные остаются как есть. */
    private fun decode(text: String): String = ENTITY.replace(text) { match ->
        val name = match.groupValues[1]
        when {
            name.startsWith("#x") || name.startsWith("#X") -> codePoint(name.drop(2).toIntOrNull(HEX), match.value)
            name.startsWith("#") -> codePoint(name.drop(1).toIntOrNull(), match.value)
            else -> NAMED[name.lowercase()] ?: match.value
        }
    }

    private fun codePoint(value: Int?, fallback: String): String =
        if (value != null && value in 1..MAX_CODE_POINT && Character.isValidCodePoint(value)) {
            String(Character.toChars(value))
        } else {
            fallback
        }

    /** Хост [url] без `www.`. */
    private fun host(url: String): String? =
        runCatching { URI(url).host }.getOrNull()?.lowercase()?.removePrefix("www.")?.takeIf { it.isNotEmpty() }

    /** Абсолютный адрес картинки относительно [base]; только `https`. */
    private fun resolve(base: String, link: String): String? {
        if (link.isEmpty()) return null
        val resolved = runCatching { URI(base).resolve(link.replace(" ", "%20")) }.getOrNull() ?: return null
        val https = resolved.scheme.equals("https", ignoreCase = true) && resolved.host != null
        return resolved.toString().takeIf { https }
    }
}
