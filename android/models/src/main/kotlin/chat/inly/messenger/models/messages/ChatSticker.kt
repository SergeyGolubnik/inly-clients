/*
 * ChatSticker.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: стикер сообщения (C-0072, ADR-079) — ссылка на картинку набора: id набора, id стикера, эмодзи.
 * Зачем: стикер не вложение — файл по сети с каждым сообщением не ходит; картинку даёт StickerStore.
 * Связи: поле ChatMessage.sticker; содержимое `st` (protocol/e2e.md § «Стикеры»).
 */

package chat.inly.messenger.models.messages

/**
 * Стикер.
 *
 * @property pack id набора (`[a-z0-9-]{1,32}`).
 * @property id id стикера в наборе.
 * @property emoji эмодзи стикера — запасной текст и подпись в списке чатов.
 */
public data class ChatSticker(val pack: String, val id: String, val emoji: String) {
    /** Годный стикер: id по формату протокола, эмодзи не пустое и короткое. */
    public val isValid: Boolean
        get() = ID.matches(pack) && ID.matches(id) && isEmoji(emoji)

    /** Стикер из «Моих». */
    public val isOwn: Boolean get() = pack == OWN_PACK

    /** Пределы протокола. */
    public companion object {
        /** Формат id набора и стикера. */
        public val ID: Regex = Regex("^[a-z0-9-]{1,32}$")

        /** Эмодзи — до 16 UTF-16 (составные с ZWJ). */
        public const val MAX_EMOJI: Int = 16

        /** Базовый набор, вшитый в приложение. */
        public const val BASE_PACK: String = "inly"

        /** «Мои стикеры» этого устройства (C-0126, ADR-115): в сообщении уходят картинкой, а не ссылкой. */
        public const val OWN_PACK: String = "my"

        /** Годное эмодзи стикера. */
        public fun isEmoji(text: String?): Boolean = !text.isNullOrBlank() && text.length <= MAX_EMOJI
    }
}
