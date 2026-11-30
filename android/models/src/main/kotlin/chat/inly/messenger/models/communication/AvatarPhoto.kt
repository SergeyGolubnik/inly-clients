/*
 * AvatarPhoto.kt
 * Inly Android · Models · Общение
 *
 * Что делает: хранит фото профиля как JPEG-байты с ключом версии.
 * Зачем: экран получает фото одним неизменяемым значением; сравнение идёт по ключу (контакт + версия), а не по
 * миллионам байтов, поэтому Compose не перерисовывает кружок зря.
 * Связи: отдаёт AvatarService (:services); рисует InlyAvatar (:designsystem).
 */

package chat.inly.messenger.models.communication

/**
 * Фото профиля.
 *
 * @property key ключ содержимого: владелец и версия, например `me:3` или `<контакт>:2`.
 * @property jpeg байты JPEG (до 512 пикселей).
 */
public class AvatarPhoto(public val key: String, public val jpeg: ByteArray) {
    /** Равенство по ключу: одна версия одного владельца — то же фото. */
    override fun equals(other: Any?): Boolean = other is AvatarPhoto && other.key == key

    /** Хэш по ключу. */
    override fun hashCode(): Int = key.hashCode()
}
