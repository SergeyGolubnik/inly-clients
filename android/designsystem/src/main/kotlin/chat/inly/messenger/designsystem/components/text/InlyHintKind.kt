/*
 * InlyHintKind.kt
 * Inly Android · Кит «Sova» · Компоненты · Текст
 *
 * Что делает: перечисляет виды поясняющего текста.
 * Зачем: подсказка и мета-строка различаются кеглем, а выбирает его смысл, а не число.
 * Связи: использует InlyHintText; аналог iOS — `InlyHintText.Kind`.
 */

package chat.inly.messenger.designsystem.components.text

/** Вид поясняющего текста. */
public enum class InlyHintKind {
    /** Подсказка под карточкой или кнопкой: `caption`. */
    HINT,

    /** Мета-строка (время, остаток сессии): `caption2`. */
    META,
}
