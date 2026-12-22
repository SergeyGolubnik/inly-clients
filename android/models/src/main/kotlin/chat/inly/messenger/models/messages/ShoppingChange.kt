/*
 * ShoppingChange.kt
 * Inly Android · Models · Покупки
 *
 * Что делает: описывает и проверяет изменение одного поля покупки.
 * Зачем: неверные версии, пустые названия и смешанные действия нельзя включать в список.
 * Связи: ShoppingItem, ShoppingList, поле shop в ChatMessage.
 */

package chat.inly.messenger.models.messages

import java.util.UUID

/**
 * Изменение одного поля позиции. Повторно отправляется с тем же [op].
 *
 * @property id идентификатор позиции.
 * @property op идентификатор действия.
 * @property rev логическая версия позиции.
 * @property name новое название.
 * @property bought куплено или снова нужно.
 * @property removed признак удаления.
 */
public data class ShoppingChange(
    val id: String,
    val op: String,
    val rev: Int,
    val name: String? = null,
    val bought: Boolean? = null,
    val removed: Boolean? = null,
) {
    /** Только канонический UUID, одно действие и допустимая версия. */
    public val valid: Boolean
        get() = uuid.matches(id) && uuid.matches(op) && rev in 1..MAX_REV &&
            listOfNotNull(name, bought, removed).size == 1 && removed != false &&
            (rev != 1 || name != null) &&
            (name == null || (name.isNotBlank() && name.length <= MAX_NAME && name == name.trim()))

    /** Пределы содержимого и создание позиции. */
    public companion object {
        /** Размер названия в единицах UTF-16. */
        public const val MAX_NAME: Int = 120

        /** Верхняя граница логической версии из контракта покупок. */
        private const val MAX_REV = 1_000_000_000

        /** Каноническая запись идентификаторов позиции и действия. */
        private val uuid = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")

        /** Новая позиция, даже если в списке уже есть одноимённая. */
        public fun add(name: String): ShoppingChange =
            ShoppingChange(UUID.randomUUID().toString(), UUID.randomUUID().toString(), 1, name = name.trim())
    }
}
