/*
 * AvatarEncoder.kt
 * Inly Android · Services · Общение · Фото профиля
 *
 * Что делает: описывает превращение выбранной картинки в JPEG для сервера.
 * Зачем: реализация использует Bitmap Android, поэтому за интерфейсом; тесты логики фото работают с фейком, а
 * геометрию кадра проверяет AvatarGeometry.
 * Связи: реализует AndroidAvatarEncoder; пользуется BackendAvatarService.
 */

package chat.inly.messenger.services.communication

/** Кодировщик фото профиля. */
internal fun interface AvatarEncoder {
    /**
     * Центральный квадрат [AvatarGeometry.SIDE] × [AvatarGeometry.SIDE] из [source] в JPEG не больше
     * [AvatarGeometry.MAX_BYTES]; `null` — это не картинка или она не сжимается до предела.
     */
    fun encode(source: ByteArray): ByteArray?
}
