/*
 * InlyHeroTitleStyle.kt
 * Inly Android · Кит «Sova» · Компоненты · Текст
 *
 * Что делает: перечисляет виды крупного заголовка.
 * Зачем: заголовок экрана и заголовок страницы онбординга различаются кеглем и выравниванием.
 * Связи: использует InlyHeroTitle; аналог iOS — `InlyHeroTitle.Style`.
 */

package chat.inly.messenger.designsystem.components.text

/** Вид крупного заголовка. */
public enum class InlyHeroTitleStyle {
    /** Заголовок экрана: слева, 42, промежуток 10. */
    SCREEN,

    /** Заголовок страницы онбординга: по центру, 28, промежуток 22. */
    PAGE,
}
