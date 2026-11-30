/*
 * BlockKind.kt
 * Inly Android · Models · Общение
 *
 * Что делает: перечисляет, кого заблокировали: контакт или гостя по ссылке.
 * Зачем: «Заблокированные» показывают гостей отдельной строкой («Гость по ссылке · блок на 24 ч»).
 * Связи: поле `kind` записи BlockRecord; значения общие с сервером (`GET /v1/blocks`).
 */

package chat.inly.messenger.models.communication

/**
 * Вид блока.
 *
 * @property wire значение поля `kind` сервера; не менять.
 */
public enum class BlockKind(public val wire: String) {
    /** Заблокирован контакт. */
    CONTACT("contact"),

    /** Заблокирован гость по ссылке-звонку, на 24 часа. */
    GUEST("guest"),
    ;

    /** Поиск по значению сервера. */
    public companion object {
        /** Вид по значению [wire]; `null` — вид этой версии приложения неизвестен. */
        public fun fromWire(wire: String?): BlockKind? = entries.firstOrNull { it.wire == wire }
    }
}
