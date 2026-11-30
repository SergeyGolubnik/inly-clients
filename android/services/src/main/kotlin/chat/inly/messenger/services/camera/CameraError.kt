/*
 * CameraError.kt
 * Inly Android · Services · Камера
 *
 * Что делает: перечисляет причины, по которым снимок не получился.
 * Зачем: ассистент говорит пользователю, что случилось, а экран при запрете камеры предлагает системные настройки.
 * Связи: возвращает CameraFrameSource; читают LookTool и AssistantToolRunner. Аналог на iOS — CameraError.swift.
 */

package chat.inly.messenger.services.camera

/** Причина неудачного снимка. */
public enum class CameraError {
    /** Пользователь не разрешил камеру. */
    PERMISSION_DENIED,

    /** Задней камеры нет или её заняло другое приложение. */
    UNAVAILABLE,

    /** Камера не отдала кадр или кадр не разобрался. */
    CAPTURE_FAILED,

    /** Кадр не пришёл за срок. */
    TIMEOUT,
}
