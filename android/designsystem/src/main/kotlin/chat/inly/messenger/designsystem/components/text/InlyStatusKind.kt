/*
 * InlyStatusKind.kt
 * Inly Android · Кит «Sova» · Компоненты · Текст
 *
 * Что делает: перечисляет виды строки статуса.
 * Зачем: статус разговора и статус настройки различаются кеглем и цветом; выбирает их смысл.
 * Связи: использует InlyStatusText; аналог iOS — `InlyStatusText.Kind`.
 */

package chat.inly.messenger.designsystem.components.text

/** Вид строки статуса. */
public enum class InlyStatusKind {
    /** Статус разговора: `subheadline`, по центру, основной цвет. */
    SESSION,

    /** Тихий статус: `footnote`, по центру, вторичный цвет. */
    COMPACT,

    /** Настройка в порядке: `footnote`, акцент. */
    OK,

    /** Настройка требует внимания: `footnote`, цвет предупреждения. */
    WARNING,
}
