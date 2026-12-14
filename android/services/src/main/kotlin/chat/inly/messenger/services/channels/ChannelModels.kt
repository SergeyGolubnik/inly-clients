/*
 * ChannelModels.kt
 * Inly Android · Services · Каналы
 *
 * Что делает: пост канала для экранов (расшифрованный) и вложение поста.
 * Зачем: экраны (Ф5) работают с готовой моделью, шифр и сервер скрыты в ChannelService.
 * Связи: ChannelService.
 */

package chat.inly.messenger.services.channels

import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.models.messages.LinkPreview

/**
 * Пост или комментарий канала.
 *
 * @property id id на сервере.
 * @property num порядковый номер в канале (порядок показа).
 * @property seq номер последнего изменения.
 * @property authorMemberId `member_id` автора.
 * @property parentId пост, к которому комментарий; `null` — это пост.
 * @property ep эпоха ключа.
 * @property createdAt создан, секунды Unix.
 * @property editedAt правлен; `null` — нет.
 * @property deleted удалён (тела нет).
 * @property pinned закреплён.
 * @property commentCount комментариев.
 * @property views просмотров (сколько участников прочитали до него).
 * @property reactions счётчики реакций по эмодзи.
 * @property myReaction моя реакция.
 * @property text текст или подпись.
 * @property attachment вложение (ключ — у устройства, скачивание — как у группы).
 * @property sticker стикер.
 * @property linkPreview превью ссылки.
 * @property authorName имя автора, как он подписался (`n`).
 * @property replyTo ответ на `num`.
 * @property locked нет ключа эпохи (или тело не открылось) — «Ждём ключ от автора канала».
 * @property mine написал я (мой `member_id`).
 */
public data class ChannelPost(
    val id: String,
    val num: Long,
    val seq: Long,
    val authorMemberId: String,
    val parentId: String?,
    val ep: Int,
    val createdAt: Long,
    val editedAt: Long?,
    val deleted: Boolean,
    val pinned: Boolean,
    val commentCount: Int,
    val views: Int,
    val reactions: Map<String, Int>,
    val myReaction: String?,
    val text: String?,
    val attachment: ChannelAttachment?,
    val sticker: ChatSticker?,
    val linkPreview: LinkPreview?,
    val authorName: String?,
    val replyTo: Long?,
    val locked: Boolean,
    val mine: Boolean,
)

/**
 * Вложение поста (зашифрованный файл группы).
 *
 * @property id id вложения на сервере.
 * @property mime тип.
 * @property name имя файла.
 * @property size размер, байт.
 */
public data class ChannelAttachment(val id: String, val mime: String, val name: String?, val size: Long)
