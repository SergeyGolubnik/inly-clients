/*
 * InlyCallControlStyle.kt
 * Inly Android · Кит «Sova» · Компоненты · Звонок
 *
 * Что делает: перечисляет виды круглой кнопки панели звонка: обычная, включённая (микрофон выключен, динамик) и
 * «Завершить».
 * Зачем: вид задаёт заливку и цвет иконки; экран не выбирает цвета сам (правило R3).
 * Связи: принимает InlyCallControlButton. Аналог на iOS — InlyCallControlButton.Style.
 */

package chat.inly.messenger.designsystem.components.call

/** Вид кнопки панели звонка. */
public enum class InlyCallControlStyle {
    /** Обычная: приглушённая заливка. */
    NORMAL,

    /** Включённая: заливка акцентом. */
    ON,

    /** «Завершить» и «Отклонить»: красная заливка. */
    END,
}
