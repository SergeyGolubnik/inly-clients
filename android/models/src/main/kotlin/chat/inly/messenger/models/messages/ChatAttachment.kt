/*
 * ChatAttachment.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: вложение сообщения на телефоне: вид, тип, имя, размер, длительность, размеры кадра, файл в папке
 * вложений, id на сервере и состояние передачи.
 * Зачем: пузырь рисуется до загрузки файла (размеры приходят с сервера), а сам файл лежит только на этом телефоне:
 * на сервере он живёт до подтверждения получателя (ADR-0037 iOS).
 * Связи: поле ChatMessage; лента сервера даёт serverId и available; файлами управляет AttachmentFiles (:services);
 * аналог на iOS — ChatAttachment.swift.
 */

package chat.inly.messenger.models.messages

/**
 * Вложение сообщения.
 *
 * @property kind вид.
 * @property mime тип содержимого.
 * @property size размер файла, байт.
 * @property name имя документа; `null` — у фото, видео и голосовых.
 * @property durationMs длительность голосового и видео, мс.
 * @property width ширина кадра фото и видео.
 * @property height высота кадра.
 * @property localFile имя файла в папке вложений; `null` — файла на телефоне нет.
 * @property translatedFile голосовое: файл переведённой речи рядом с оригиналом; `null` — не переводили (ADR-0044).
 * @property serverId id вложения на сервере; `null` — своё ещё не загружено.
 * @property available файл ещё лежит на сервере: чужое можно скачать.
 * @property transfer передача сейчас.
 * @property progress доля передачи 0…1, пока [transfer] не `IDLE`.
 * @property videoNote видеокружок: квадратное видео показывается кругом (`vn`, C-0054, ADR-074).
 * @property stickerEmoji эмодзи своего стикера: картинка без пузыря (`sk`, C-0126, ADR-115); `null` — обычное.
 */
public data class ChatAttachment(
    val kind: AttachmentKind,
    val mime: String,
    val size: Long,
    val name: String? = null,
    val durationMs: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val localFile: String? = null,
    val translatedFile: String? = null,
    val serverId: String? = null,
    val available: Boolean = false,
    val transfer: AttachmentTransfer = AttachmentTransfer.IDLE,
    val progress: Float = 0f,
    val videoNote: Boolean = false,
    val stickerEmoji: String? = null,
) {
    /** Квадратное видео: только такое показывается кружком (e2e.md § «Видеокружок»). */
    public val isSquareVideo: Boolean
        get() = kind == AttachmentKind.VIDEO && width != null && width > 0 && width == height

    /** Картинка, которая может быть своим стикером (e2e.md § «Свой стикер»). */
    public val canBeSticker: Boolean
        get() = kind == AttachmentKind.IMAGE && mime.lowercase() in STICKER_TYPES && size <= MAX_STICKER_BYTES

    /** Файл есть на телефоне. */
    public val isLocal: Boolean get() = localFile != null

    /** Чужое уже не скачать: на телефоне нет, на сервере удалено (срок или «удалить у всех»). */
    public val isGone: Boolean get() = !isLocal && !available && transfer == AttachmentTransfer.IDLE

    /** Пределы своего стикера (e2e.md § «Свой стикер»). */
    public companion object {
        /** Типы картинки с прозрачностью. */
        public val STICKER_TYPES: Set<String> = setOf("image/webp", "image/png")

        /** Самый большой файл стикера, байт. */
        public const val MAX_STICKER_BYTES: Long = 1024L * 1024
    }
}
