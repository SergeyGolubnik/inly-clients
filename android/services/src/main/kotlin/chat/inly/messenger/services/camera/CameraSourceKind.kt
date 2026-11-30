/*
 * CameraSourceKind.kt
 * Inly Android · Services · Камера
 *
 * Что делает: перечисляет источники снимка.
 * Зачем: подпись карточки снимка («снимок с камеры телефона») выбирает экран по значению, а не по строке сервиса.
 * Связи: отдаёт CameraFrameSource; читает ConversationViewModel.
 */

package chat.inly.messenger.services.camera

/** Источник снимка. */
public enum class CameraSourceKind {
    /** Задняя камера телефона. */
    PHONE,
}
