/*
 * LinkPreview.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: хранит превью ссылки сообщения — адрес, заголовок, описание, сайт и признак «картинка превью — вложение
 * этого сообщения»; находит в тексте первую ссылку `https://`.
 * Зачем: превью строит отправитель и кладёт в шифрованное содержимое (`lp`, protocol/e2e.md § «Превью ссылок»,
 * ADR-073): сервер ссылку не видит, получатель по ссылке ничего не загружает.
 * Связи: поле ChatMessage.linkPreview; строит LinkPreviewLoader; шифрует SealedMessagesBackend; аналог на iOS —
 * LinkPreview.swift.
 */

package chat.inly.messenger.models.messages

/**
 * Превью ссылки.
 *
 * @property url ссылка ровно как в тексте (`u`).
 * @property title заголовок (`t`).
 * @property description описание (`d`).
 * @property site сайт (`s`).
 * @property image картинка превью — вложение этого сообщения (`img`).
 */
public data class LinkPreview(
    val url: String,
    val title: String? = null,
    val description: String? = null,
    val site: String? = null,
    val image: Boolean = false,
) {
    /** Годно для [text]: ссылка есть в тексте, есть заголовок или описание. */
    public fun fits(text: String?): Boolean =
        !text.isNullOrEmpty() && url.isNotEmpty() && text.contains(url) && (title != null || description != null)

    /** Пределы и правила полей (protocol/e2e.md § «Превью ссылок»). */
    public companion object {
        /** Длина ссылки. */
        public const val URL_MAX: Int = 2_048

        /** Длина заголовка. */
        public const val TITLE_MAX: Int = 200

        /** Длина описания. */
        public const val DESCRIPTION_MAX: Int = 300

        /** Длина названия сайта. */
        public const val SITE_MAX: Int = 60

        /** Знаки, которыми ссылка в тексте не заканчивается (конец предложения, кавычки). */
        private const val TRAILING = ".,;:!?'\"»“”’)]}>"

        /** Начало ссылки: `https://` после начала текста или не буквы/цифры. */
        private val START = Regex("(?i)(?<![\\p{L}\\p{N}])https://")

        /**
         * Первая ссылка `https://` в [text] ровно как в тексте: до пробела, без знаков препинания в конце (закрывающая
         * скобка остаётся, если в ссылке есть открывающая); пустая, длиннее [URL_MAX] или без хоста — `null`.
         */
        public fun firstLink(text: String?): String? {
            if (text.isNullOrEmpty()) return null
            for (match in START.findAll(text)) {
                val start = match.range.first
                var end = start
                while (end < text.length && !text[end].isWhitespace()) end++
                var link = text.substring(start, end)
                while (link.isNotEmpty() && link.last() in TRAILING) {
                    val last = link.last()
                    val balanced = last == ')' && link.count { it == '(' } >= link.count { it == ')' }
                    if (balanced) break
                    link = link.dropLast(1)
                }
                val host = link.substring(match.value.length).substringBefore('/').substringBefore('?')
                    .substringBefore('#')
                if (host.isNotEmpty() && host.contains('.') && link.length <= URL_MAX) return link
            }
            return null
        }
    }
}
