/*
 * StickerStore.kt
 * Inly Android · Services · Стикеры
 *
 * Что делает: наборы стикеров на устройстве (C-0072, ADR-079): вшитый базовый набор, загруженные с сервера целиком,
 *   картинки по ссылке `st`, «недавние» и «Мои стикеры» (C-0126) — только на этом устройстве.
 * Зачем: стикер — ссылка на набор, а не файл; картинку для ленты и пикера даёт это хранилище.
 * Связи: StickerService (реализация); ChatSticker; протокол — e2e.md § «Стикеры».
 */

package chat.inly.messenger.services.stickers

import chat.inly.messenger.models.messages.ChatSticker
import kotlinx.coroutines.flow.StateFlow

/**
 * Набор стикеров.
 *
 * @property id id набора.
 * @property v версия.
 * @property title название по языкам (`ru`, `en`).
 * @property cover обложка — стикер набора.
 * @property stickers стикеры по порядку манифеста.
 */
public data class StickerPack(
    val id: String,
    val v: Int,
    val title: Map<String, String>,
    val cover: ChatSticker,
    val stickers: List<ChatSticker>,
) {
    /** Название на языке [language], иначе английское, иначе id. */
    public fun title(language: String): String = title[language] ?: title["en"] ?: id
}

/** Наборы и картинки стикеров. */
public interface StickerStore {
    /** Наборы на устройстве: базовый первым, затем загруженные. */
    public val packs: StateFlow<List<StickerPack>>

    /** Недавно отправленные с этого устройства, новые первыми. */
    public val recent: StateFlow<List<ChatSticker>>

    /** WebP картинки [sticker]; `null` — набора или стикера нет на устройстве (показать эмодзи). */
    public fun image(sticker: ChatSticker): ByteArray?

    /** Набор [pack] на устройстве: есть — сразу `true`, нет — качает целиком с сервера; не вышло — `false`. */
    public suspend fun ensure(pack: String): Boolean

    /** Стикер отправлен — в начало «недавних». */
    public fun used(sticker: ChatSticker)

    /** «Мои стикеры» (C-0126, ADR-115): только на этом устройстве, новые первыми. */
    public val own: StateFlow<List<ChatSticker>>

    /**
     * Кладёт картинку [image] (WebP или PNG) в «Мои» с эмодзи [emoji]; та же картинка — поднимается наверх.
     * Не подошла (тип, размер, эмодзи) или мест нет — `null`.
     */
    public suspend fun addOwn(image: ByteArray, emoji: String): ChatSticker?

    /** Убирает стикер [id] из «Моих» и «недавних»; отправленные сообщения остаются. */
    public suspend fun removeOwn(id: String)
}
