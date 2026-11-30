/*
 * CameraCapture.kt
 * Inly Android · Services · Камера
 *
 * Что делает: описывает итог снимка: JPEG или причина отказа.
 * Зачем: ошибки камеры ловятся на границе ввода-вывода и дальше идут значением, а не исключением
 * (.tech/conventions.md §3).
 * Связи: возвращает CameraFrameSource; читают LookTool и AssistantToolRunner.
 */

package chat.inly.messenger.services.camera

/** Итог снимка. */
public sealed interface CameraCapture {
    /**
     * Снимок получен.
     *
     * @property jpeg JPEG, уже уменьшенный по правилам снимков разговора.
     */
    public class Photo(public val jpeg: ByteArray) : CameraCapture

    /**
     * Снимка нет.
     *
     * @property error причина.
     */
    public data class Failed(val error: CameraError) : CameraCapture
}
