/*
 * OwnStickers.kt
 * Inly Android · Services · Стикеры
 *
 * Что делает: «Мои стикеры» (C-0126, ADR-115): картинки `<dir>/<id>.img` и список `<dir>/own.json`; вложение
 *   сообщения из своего стикера.
 * Зачем: свой стикер уходит собеседнику шифрованной картинкой с признаком `sk`, на сервере наборов его нет.
 * Связи: StickerService; ChatAttachment.stickerEmoji; протокол — e2e.md § «Свой стикер». Без Android API.
 */

package chat.inly.messenger.services.stickers

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.services.messages.AttachmentFiles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Файлы и список «Моих стикеров» в папке [dir]; звать не из главного потока, кроме [stickers]. */
internal class OwnStickers(private val dir: File) {
    private val _stickers = MutableStateFlow(read())

    /** Новые первыми. */
    val stickers: StateFlow<List<ChatSticker>> = _stickers.asStateFlow()

    /** Картинка стикера [id]; нет — `null`. */
    fun image(id: String): ByteArray? =
        if (ChatSticker.ID.matches(id)) runCatching { file(id).readBytes() }.getOrNull() else null

    /** Добавить картинку; повтор той же — наверх с новым эмодзи. */
    @Synchronized
    fun add(image: ByteArray, emoji: String): ChatSticker? {
        val size = StickerPicture.of(image)
        if (size == null || image.size > ChatAttachment.MAX_STICKER_BYTES || !ChatSticker.isEmoji(emoji)) return null
        val sticker = ChatSticker(ChatSticker.OWN_PACK, idOf(image), emoji)
        val others = _stickers.value.filter { it.id != sticker.id }
        if (others.size >= MAX) return null
        return try {
            dir.mkdirs()
            file(sticker.id).writeBytes(image)
            save(listOf(sticker) + others)
            sticker
        } catch (error: IOException) {
            AppLog.note("мои стикеры: не сохранён (${error.javaClass.simpleName})")
            null
        }
    }

    /** Убрать стикер [id] и его файл. */
    @Synchronized
    fun remove(id: String) {
        val left = _stickers.value.filter { it.id != id }
        if (left.size == _stickers.value.size) return
        runCatching { save(left) }.onSuccess { file(id).delete() }
    }

    /** Список на диск через временный файл, затем в память. */
    private fun save(list: List<ChatSticker>) {
        val temp = File(dir, "$LIST.tmp")
        temp.writeText(JSON.encodeToString(LIST_SERIALIZER, list.map { StickerItemDto(it.id, it.emoji) }))
        if (!temp.renameTo(File(dir, LIST))) throw IOException("rename")
        _stickers.value = list
    }

    private fun read(): List<ChatSticker> = runCatching {
        JSON.decodeFromString(LIST_SERIALIZER, File(dir, LIST).readText())
            .map { ChatSticker(ChatSticker.OWN_PACK, it.i, it.e) }
            .filter { it.isValid && file(it.id).isFile }
    }.getOrDefault(emptyList())

    private fun file(id: String): File = File(dir, "$id.img")

    /** Пределы и имена. */
    internal companion object {
        private val JSON = Json { ignoreUnknownKeys = true }
        private val LIST_SERIALIZER = ListSerializer(StickerItemDto.serializer())
        private const val LIST = "own.json"
        private const val ID_LENGTH = 32

        /** Сколько своих стикеров держит устройство. */
        const val MAX = 200

        /** id — начало SHA-256 картинки: одна картинка не попадёт в список дважды. */
        fun idOf(image: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(image)
            .joinToString("") { "%02x".format(it) }.take(ID_LENGTH)
    }
}

/**
 * Тип и размеры картинки стикера по заголовку файла: без декодера, одинаково на телефоне и десктопе.
 *
 * @property mime `image/webp` или `image/png`.
 * @property width ширина.
 * @property height высота.
 */
public data class StickerPicture(val mime: String, val width: Int, val height: Int) {
    /** Разбор заголовка. */
    @Suppress("MagicNumber") // смещения полей из описаний форматов PNG и WebP
    public companion object {
        /** Наибольшая сторона принятой картинки: чужая сборка могла прислать крупнее 512. */
        private const val MAX_SIDE = 1024

        /** Описание картинки [bytes]; не WebP и не PNG, пустая или слишком большая — `null`. */
        public fun of(bytes: ByteArray): StickerPicture? {
            if (bytes.size < 32) return null
            fun at(i: Int) = bytes[i].toInt() and 0xFF
            fun tag(from: Int) = String(bytes, from, 4, Charsets.ISO_8859_1)
            val found = when {
                tag(0).endsWith("PNG") -> StickerPicture(
                    "image/png",
                    (at(16) shl 24) or (at(17) shl 16) or (at(18) shl 8) or at(19),
                    (at(20) shl 24) or (at(21) shl 16) or (at(22) shl 8) or at(23),
                )
                tag(0) != "RIFF" || tag(8) != "WEBP" -> null
                else -> when (tag(12)) {
                    "VP8X" -> webp(
                        1 + (at(24) or (at(25) shl 8) or (at(26) shl 16)),
                        1 + (at(27) or (at(28) shl 8) or (at(29) shl 16)),
                    )
                    "VP8L" -> webp(
                        1 + (at(21) or ((at(22) and 0x3F) shl 8)),
                        1 + ((at(22) shr 6) or (at(23) shl 2) or ((at(24) and 0x0F) shl 10)),
                    )
                    "VP8 " -> webp((at(26) or (at(27) shl 8)) and 0x3FFF, (at(28) or (at(29) shl 8)) and 0x3FFF)
                    else -> null
                }
            }
            return found?.takeIf { it.width in 1..MAX_SIDE && it.height in 1..MAX_SIDE }
        }

        private fun webp(width: Int, height: Int) = StickerPicture("image/webp", width, height)
    }
}

/** Вложение своего стикера [sticker]: копия картинки в папке вложений [files]; картинки нет — `null`. */
public fun StickerStore.ownAttachment(sticker: ChatSticker, files: AttachmentFiles): ChatAttachment? {
    val bytes = image(sticker) ?: return null
    val picture = StickerPicture.of(bytes) ?: return null
    return ChatAttachment(
        kind = AttachmentKind.IMAGE,
        mime = picture.mime,
        size = bytes.size.toLong(),
        width = picture.width,
        height = picture.height,
        localFile = files.write(bytes, picture.mime.substringAfter('/')),
        stickerEmoji = sticker.emoji,
    )
}
