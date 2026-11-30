/*
 * GallerySensitivity.kt
 * Inly Android · Кит «Sova» · Каталог
 *
 * Что делает: образец значений для сегментированного выбора в каталоге кита.
 * Зачем: каталог показывает выбор на своих данных и не тянет модели приложения.
 * Связи: использует InlyKitGallery; только отладочная сборка; аналог iOS — GallerySensitivity.swift.
 */

package chat.inly.messenger.designsystem.gallery

/** Демо-чувствительность для каталога кита. */
internal enum class GallerySensitivity {
    /** Низкая. */
    LOW,

    /** Средняя. */
    MEDIUM,

    /** Высокая. */
    HIGH,
}
