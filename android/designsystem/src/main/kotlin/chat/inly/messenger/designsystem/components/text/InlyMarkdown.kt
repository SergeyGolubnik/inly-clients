/*
 * InlyMarkdown.kt
 * Inly Android · Кит «Sova» · Компоненты · Текст
 *
 * Что делает: превращает markdown ответа Inly в размеченный текст: заголовки и **жирный** — полужирным, *курсив* и
 * `код`, маркеры списка «•», ссылки `[заголовок](адрес)` и голые адреса — нажимаемыми (открывает система).
 * Зачем: модель отвечает markdown-ом, а источники приложение дописывает ссылками (ADR-0038 iOS); «звёздочки» в пузыре
 * выглядели бы ошибкой, а ссылки без нажатия — тупиком. Ссылки только `http` и `https`.
 * Связи: пользуется InlyMessageBubble (параметр `markdown`); чистая функция, проверяется юнит-тестом.
 */
package chat.inly.messenger.designsystem.components.text

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle

/** Разметка ответа. */
internal object InlyMarkdown {
    /** Строка-заголовок: решётки в начале. */
    private val HEADING = Regex("^#{1,6}[ \\t]+")

    /** Маркер списка в начале строки: «- » и «* » с отступом. */
    private val BULLET = Regex("^(\\s*)[*-][ \\t]+")

    /** Блок кода в тройных кавычках: ограждение снимается. */
    private val FENCE = Regex("^```.*$")

    /** Номера групп в [INLINE]: жирный звёздочками. */
    private const val BOLD_STARS = 1

    /** Жирный подчёркиваниями. */
    private const val BOLD_UNDERSCORES = 2

    /** Код. */
    private const val CODE = 3

    /** Заголовок ссылки. */
    private const val LINK_TITLE = 4

    /** Адрес ссылки. */
    private const val LINK_URL = 5

    /** Курсив. */
    private const val ITALIC = 6

    /** Голый адрес. */
    private const val BARE_URL = 7

    /** Кусок разметки внутри строки: жирный, код, ссылка, курсив, голый адрес. */
    private val INLINE = Regex(
        "\\*\\*(.+?)\\*\\*|__(.+?)__|`([^`]+)`|\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)|" +
            "(?<![\\w*])\\*([^*\\s][^*\\n]*?)\\*(?![\\w*])|(https?://[^\\s)<>]+)",
    )

    /** Текст [text] с разметкой; [linkColor] — цвет ссылок. */
    fun annotate(text: String, linkColor: Color): AnnotatedString = buildAnnotatedString {
        // Строки текста.
        val lines = text.split('\n')
        lines.forEachIndexed { index, raw ->
            if (!FENCE.matches(raw)) {
                line(raw, linkColor)
                if (index != lines.lastIndex) append('\n')
            }
        }
    }.let(::trimTrailingNewline)

    /** Убирает перевод строки, оставшийся от снятого ограждения кода в конце. */
    private fun trimTrailingNewline(text: AnnotatedString): AnnotatedString =
        if (text.endsWith('\n')) text.subSequence(0, text.length - 1) else text

    /** Одна строка: заголовок, пункт списка или обычный текст. */
    private fun AnnotatedString.Builder.line(raw: String, linkColor: Color) {
        when {
            HEADING.containsMatchIn(raw) ->
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { inline(raw.replace(HEADING, ""), linkColor) }
            BULLET.containsMatchIn(raw) -> {
                append(BULLET.find(raw)?.groupValues?.get(1).orEmpty())
                append("• ")
                inline(raw.replace(BULLET, ""), linkColor)
            }
            else -> inline(raw, linkColor)
        }
    }

    /** Разметка внутри строки. */
    private fun AnnotatedString.Builder.inline(text: String, linkColor: Color) {
        // Где кончился прошлый кусок разметки.
        var position = 0
        for (match in INLINE.findAll(text)) {
            append(text.substring(position, match.range.first))
            piece(match, linkColor)
            position = match.range.last + 1
        }
        append(text.substring(position))
    }

    /** Один найденный кусок разметки. */
    private fun AnnotatedString.Builder.piece(match: MatchResult, linkColor: Color) {
        // Группы: 1 и 2 — жирный, 3 — код, 4 и 5 — ссылка, 6 — курсив, 7 — голый адрес.
        val groups = match.groupValues
        when {
            groups[BOLD_STARS].isNotEmpty() || groups[BOLD_UNDERSCORES].isNotEmpty() ->
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(groups[BOLD_STARS].ifEmpty { groups[BOLD_UNDERSCORES] })
                }
            groups[CODE].isNotEmpty() ->
                withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(groups[CODE]) }
            groups[LINK_URL].isNotEmpty() -> link(groups[LINK_TITLE], groups[LINK_URL], linkColor)
            groups[ITALIC].isNotEmpty() ->
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(groups[ITALIC]) }
            else -> link(groups[BARE_URL], groups[BARE_URL], linkColor)
        }
    }

    /** Нажимаемая ссылка с заголовком [title] на [url]. */
    private fun AnnotatedString.Builder.link(title: String, url: String, linkColor: Color) {
        // Вид ссылки: цвет и подчёркивание.
        val style = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
        withLink(LinkAnnotation.Url(url, style)) { append(title) }
    }
}
