/*
 * ShoppingItem.kt
 * Inly Android · Models · Покупки
 *
 * Что делает: хранит видимое состояние покупки и создаёт следующие действия.
 * Зачем: каждое новое действие получает следующую версию и свой идентификатор.
 * Связи: ShoppingList, ShoppingChange, экраны покупок Android и десктопа.
 */

package chat.inly.messenger.models.messages

import java.util.UUID

/**
 * Видимая позиция списка с максимальной известной версией.
 *
 * @property id идентификатор позиции.
 * @property name новое название.
 * @property bought куплено или снова нужно.
 * @property rev логическая версия позиции.
 */
public data class ShoppingItem(val id: String, val name: String, val bought: Boolean, val rev: Int) {
    /** Исправление названия или количества. */
    public fun rename(name: String): ShoppingChange =
        ShoppingChange(id, UUID.randomUUID().toString(), rev + 1, name = name.trim())

    /** Явное состояние вместо переключения, которое при повторе отменило бы само себя. */
    public fun check(bought: Boolean): ShoppingChange =
        ShoppingChange(id, UUID.randomUUID().toString(), rev + 1, bought = bought)

    /** Окончательное удаление позиции. */
    public fun remove(): ShoppingChange = ShoppingChange(id, UUID.randomUUID().toString(), rev + 1, removed = true)
}
