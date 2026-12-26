/*
 * FakeStickerStore.kt
 * Inly Android · Services · Тестовые фейки
 *
 * Что делает: наборы стикеров в памяти для тестов: наборы и «недавние» задаются тестом, картинки — из карты байтов,
 * каждый вызов записывается, загрузка набора отвечает заданным исходом.
 * Зачем: ViewModel чата проверяется без файлов, ресурсов и сети (C-0072).
 * Связи: подменяет StickerStore; боевая реализация — StickerService (внутри :services).
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.services.stickers.StickerPack
import chat.inly.messenger.services.stickers.StickerStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Наборы стикеров в памяти. */
public class FakeStickerStore : StickerStore {
    /** Наборы на устройстве: тест задаёт напрямую. */
    public val mutablePacks: MutableStateFlow<List<StickerPack>> = MutableStateFlow(emptyList())

    /** Наборы только для чтения. */
    override val packs: StateFlow<List<StickerPack>> = mutablePacks

    /** Недавние: тест задаёт напрямую. */
    public val mutableRecent: MutableStateFlow<List<ChatSticker>> = MutableStateFlow(emptyList())

    /** Недавние только для чтения. */
    override val recent: StateFlow<List<ChatSticker>> = mutableRecent

    /** Картинки стикеров, байт; нет записи — картинки нет. */
    public val images: MutableMap<ChatSticker, ByteArray> = mutableMapOf()

    /** Наборы, которые просили догрузить. */
    public val ensured: MutableList<String> = mutableListOf()

    /** Исход загрузки набора: `false` — набора нет на сервере. */
    public var ensureResult: Boolean = true

    /** Стикеры, которые отправляли: по ним пишется «недавние». */
    public val usedStickers: MutableList<ChatSticker> = mutableListOf()

    /** Картинка стикера: из карты байтов, иначе её нет. */
    override fun image(sticker: ChatSticker): ByteArray? = images[sticker]

    /** Загрузка набора: записывается вызов, исход — [ensureResult]. */
    override suspend fun ensure(pack: String): Boolean {
        ensured += pack
        return ensureResult
    }

    /** Стикер отправлен: попадает в начало «недавних», как в StickerService. */
    override fun used(sticker: ChatSticker) {
        usedStickers += sticker
        mutableRecent.value = (listOf(sticker) + mutableRecent.value.filter { it != sticker }).take(RECENT)
    }

    /** «Мои»: тест задаёт напрямую. */
    public val mutableOwn: MutableStateFlow<List<ChatSticker>> = MutableStateFlow(emptyList())

    /** «Мои» только для чтения. */
    override val own: StateFlow<List<ChatSticker>> = mutableOwn

    /** Примет ли хранилище следующую картинку. */
    public var acceptsOwn: Boolean = true

    /** Свой стикер: id по порядку. */
    override suspend fun addOwn(image: ByteArray, emoji: String): ChatSticker? {
        if (!acceptsOwn) return null
        val sticker = ChatSticker(ChatSticker.OWN_PACK, "own-${mutableOwn.value.size}", emoji)
        images[sticker] = image
        mutableOwn.value = listOf(sticker) + mutableOwn.value
        return sticker
    }

    /** Убран из «Моих». */
    override suspend fun removeOwn(id: String) {
        mutableOwn.value = mutableOwn.value.filter { it.id != id }
    }

    /** Пределы фейка. */
    private companion object {
        /** Сколько «недавних» держит хранилище (как StickerService). */
        const val RECENT = 16
    }
}
