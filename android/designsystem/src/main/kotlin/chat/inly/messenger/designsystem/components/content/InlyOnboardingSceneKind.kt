/*
 * InlyOnboardingSceneKind.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: перечисляет сцены иллюстраций онбординга: свои рядом, без номера, переписка у вас, голос и видео.
 * Зачем: страница онбординга выбирает картинку по смыслу, а не по имени файла.
 * Связи: использует InlyOnboardingScene и InlyOnboardingArtwork; аналог iOS — `InlyOnboardingScene.Scene`.
 */

package chat.inly.messenger.designsystem.components.content

/** Сцена страницы онбординга: четыре страницы, по одной мысли на странице. */
public enum class InlyOnboardingSceneKind {
    /** Свои рядом: двое внутри незамкнутого круга. */
    PEOPLE,

    /** Без номера: QR-код и звено ссылки. */
    INVITE,

    /** Переписка у вас: устройство с замком в кольце. */
    PRIVACY,

    /** Голос и видео: окно видео и звуковая волна. */
    VIDEO,
}
