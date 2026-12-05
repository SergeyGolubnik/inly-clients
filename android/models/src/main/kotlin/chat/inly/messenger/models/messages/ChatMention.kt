/*
 * ChatMention.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: хранит упоминание участника группы в тексте сообщения — member_id и отрезок «@Имя» (смещение и длина
 * в единицах UTF-16, как индексы String в Kotlin).
 * Зачем: разметка уходит внутри шифрованного содержимого (`m`, protocol/groups.md § «Упоминания», ADR-072): получатель
 * подсвечивает отрезок и понимает, что упомянули его, а имена у каждого свои — по тексту их не распознать.
 * Связи: поле ChatMessage.mentions; шифрует SealedMessagesBackend; аналог на iOS — ChatMention.swift.
 */

package chat.inly.messenger.models.messages

/**
 * Упоминание участника группы.
 *
 * @property memberId `member_id` упомянутого.
 * @property offset начало отрезка «@Имя» в тексте (UTF-16).
 * @property length длина отрезка.
 */
public data class ChatMention(
    val memberId: String,
    val offset: Int,
    val length: Int,
) {
    /** Конец отрезка (не включая). */
    public val end: Int get() = offset + length

    /** Правила разметки. */
    public companion object {
        /** Предел упоминаний в одном сообщении (как `mentions` протокола). */
        public const val MAX: Int = 50

        /**
         * Годные упоминания для [text]: отрезок внутри текста, начинается с «@», длина > 1, без пересечений;
         * по порядку в тексте, не больше [MAX]. Неверные пропускаются (groups.md).
         */
        public fun valid(text: String?, mentions: List<ChatMention>): List<ChatMention> {
            if (text.isNullOrEmpty() || mentions.isEmpty()) return emptyList()
            var lastEnd = 0
            return mentions.sortedBy { it.offset }.filter { m ->
                val ok = m.offset >= lastEnd && m.length > 1 && m.end <= text.length && text[m.offset] == '@'
                if (ok) lastEnd = m.end
                ok
            }.take(MAX)
        }

        /** Сдвиг после обрезки [dropped] символов в начале текста; что выпало за начало — пропадает. */
        public fun shifted(mentions: List<ChatMention>, dropped: Int): List<ChatMention> =
            mentions.mapNotNull { m -> m.copy(offset = m.offset - dropped).takeIf { it.offset >= 0 } }

        /**
         * Упоминания старого текста [old] после правки на [new]: каждое «@Имя» ищется в новом тексте по порядку;
         * не нашлось — упоминание снято.
         */
        public fun carried(old: String?, new: String, mentions: List<ChatMention>): List<ChatMention> {
            if (old == null) return emptyList()
            var from = 0
            return valid(old, mentions).mapNotNull { m ->
                val token = old.substring(m.offset, m.end)
                val at = new.indexOf(token, from).takeIf { it >= 0 } ?: return@mapNotNull null
                from = at + token.length
                m.copy(offset = at)
            }
        }
    }
}
