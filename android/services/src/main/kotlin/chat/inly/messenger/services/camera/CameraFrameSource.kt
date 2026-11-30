/*
 * CameraFrameSource.kt
 * Inly Android · Services · Камера
 *
 * Что делает: описывает источник снимков ассистента: снять кадр того, что видит пользователь, и уменьшить его.
 * Зачем: ассистент «смотрит» через этот интерфейс, поэтому камера телефона заменяется камерой очков (вкус
 * `glasses`) без правок в инструментах; в тестах — фейк.
 * Связи: реализует PhoneCameraSource; читают LookTool, PriceLookupTool и AssistantToolRunner.
 * Аналог на iOS — CameraFrameSource.swift.
 */

package chat.inly.messenger.services.camera

/** Источник снимков ассистента. */
public interface CameraFrameSource {
    /** Откуда снимок — для подписи карточки снимка и журнала. */
    public val source: CameraSourceKind

    /** Снимает кадр и уменьшает его по правилам [policy]. */
    public suspend fun capture(policy: ImagePolicy): CameraCapture
}
