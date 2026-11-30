/*
 * InlyIconButtonStyle.kt
 * Inly Android · Кит «Sova» · Компоненты · Кнопки
 *
 * Что делает: перечисляет виды кнопки-иконки.
 * Зачем: вид — смысловой выбор: обычное действие, главное действие строки, малозаметное действие.
 * Связи: использует InlyIconButton и InlyResultRow; аналог iOS — `InlyIconButton.Style`.
 */

package chat.inly.messenger.designsystem.components.buttons

/** Вид кнопки-иконки. */
public enum class InlyIconButtonStyle {
    /** Иконка без рамки, цвет — от окружения. */
    PLAIN,

    /** Иконка цвета акцента в приглушённой капсуле: главное действие строки (обмен языков, маршрут). */
    BORDERED,

    /** Иконка без рамки вторичного цвета: малозаметное действие (удалить заметку). */
    MUTED,
}
