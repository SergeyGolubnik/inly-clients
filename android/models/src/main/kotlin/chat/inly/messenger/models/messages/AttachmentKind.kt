/*
 * AttachmentKind.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: перечисляет виды вложения сообщения: фото, видео, документ, голосовое.
 * Зачем: сервер знает вид по слову (`kind` в `POST /v1/messages/attachments` и в ленте), а правила приложения —
 * автозагрузка, подготовка файла, пузырь — зависят от вида.
 * Связи: поле ChatAttachment; разбирает и пишет :services (MessageDto); аналог на iOS — ChatAttachment.Kind.
 */

package chat.inly.messenger.models.messages

/**
 * Вид вложения.
 *
 * @property wire значение поля `kind` в протоколе сервера.
 */
public enum class AttachmentKind(public val wire: String) {
    /** Фото. */
    IMAGE("image"),

    /** Видео. */
    VIDEO("video"),

    /** Документ любого типа. */
    FILE("file"),

    /** Голосовое сообщение. */
    VOICE("voice"),
    ;

    /** Разбор вида из ответа сервера. */
    public companion object {
        /** Вид по слову сервера; неизвестное слово — `null` (запись ленты с таким вложением пропускается). */
        public fun fromWire(wire: String?): AttachmentKind? = entries.firstOrNull { it.wire == wire }
    }
}
