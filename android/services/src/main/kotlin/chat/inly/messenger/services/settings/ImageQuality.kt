/*
 * ImageQuality.kt
 * Inly Android · Services · Настройки
 *
 * Что делает: перечисляет качество картинок, которые рисует Inly в чате: черновое, обычное, высокое.
 * Зачем: выбор пользователя уходит серверу в запросе чата (`image.quality`); выше качество — дольше и дороже (Ф5 iOS).
 * Связи: поле Capabilities; хранит StoredCapabilitySettings; шлёт запрос возможностей;
 * выбирается на экране «Возможности».
 * Аналог на iOS — ImageQuality.
 */

package chat.inly.messenger.services.settings

/**
 * Качество картинок в чате Inly.
 *
 * @property wire значение поля `image.quality` запроса и записи в настройках.
 */
public enum class ImageQuality(public val wire: String) {
    /** Быстро и дёшево, заметно хуже. */
    LOW("low"),

    /** Обычное (по умолчанию). */
    MEDIUM("medium"),

    /** Высокое: дольше и дороже. */
    HIGH("high"),
    ;

    /** Разбор записи. */
    public companion object {
        /** Качество по записи [wire]; нет записи или неизвестное — обычное. */
        public fun fromWire(wire: String?): ImageQuality = entries.firstOrNull { it.wire == wire } ?: MEDIUM
    }
}
