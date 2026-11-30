/*
 * LinkKind.kt
 * Inly Android · Models · Общение
 *
 * Что делает: перечисляет, что скрывает ссылка `/c/<код>`: приглашение в контакты или звонок.
 * Зачем: по виду ссылки их не различить — приложение узнаёт у сервера (`GET /v1/links/:code`).
 * Связи: поле `kind` модели LinkInfo.
 */

package chat.inly.messenger.models.communication

/**
 * Вид ссылки.
 *
 * @property wire значение поля `kind` сервера; не менять.
 */
public enum class LinkKind(public val wire: String) {
    /** Приглашение в контакты. */
    CONTACT("contact"),

    /** Звонок по ссылке (блок E). */
    CALL("call"),
    ;

    /** Поиск по значению сервера. */
    public companion object {
        /** Вид по значению [wire]; `null` — вид этой версии приложения неизвестен. */
        public fun fromWire(wire: String?): LinkKind? = entries.firstOrNull { it.wire == wire }
    }
}
