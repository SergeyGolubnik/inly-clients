/*
 * StickerDto.kt
 * Inly Android · Services · E2E
 *
 * Что делает: стикер в шифрованном содержимом (`st`), в хранилище истории и в пакете истории — C-0072, ADR-079.
 * Зачем: стикер — ссылка `{p, i, e}` на картинку набора, а не вложение.
 * Связи: E2eContent.st; StoredMessage.sticker и колонка `sticker` (MessageRow); HistoryMessage.sticker;
 *   протокол — e2e.md § «Стикеры», history-package.md.
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.models.messages.ChatSticker
import kotlinx.serialization.Serializable

/**
 * Стикер: `{p, i, e}`.
 *
 * @property p id набора.
 * @property i id стикера.
 * @property e эмодзи.
 */
@Serializable
public data class StickerDto(val p: String, val i: String, val e: String) {
    /** Модель; кривой (формат id, пустое эмодзи) — `null`, сообщение остаётся текстом. */
    public fun model(): ChatSticker? = ChatSticker(p.lowercase(), i.lowercase(), e).takeIf { it.isValid }

    /** Преобразование из модели. */
    public companion object {
        /** Запись по стикеру [sticker]. */
        public fun of(sticker: ChatSticker): StickerDto = StickerDto(sticker.pack, sticker.id, sticker.emoji)
    }
}
