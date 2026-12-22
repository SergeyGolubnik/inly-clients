/*
 * ShoppingList.kt
 * Inly Android · Models · Покупки
 *
 * Что делает: сводит изменения одной группы независимо от порядка их доставки.
 * Зачем: отметка из магазина не должна затереть исправленное дома количество (ADR-098).
 * Связи: ChatMessage, ShoppingChange, ShoppingItem.
 */

package chat.inly.messenger.models.messages

/**
 * Список группы с состоянием очереди, включая ещё не отправленные удаления.
 *
 * @property items видимые позиции.
 * @property pending есть изменения без подтверждения.
 * @property failedIds строки для повтора отправки.
 */
public data class ShoppingList(val items: List<ShoppingItem>, val pending: Boolean, val failedIds: List<String>) {
    /** Сборка из локальной истории одной группы. */
    public companion object {
        /** Равные версии различаем по идентификатору действия, без часов устройства. */
        private val order = compareBy<ShoppingChange>({ it.rev }, { it.op })

        /** Порядок показа одинаков на всех устройствах, включая офлайн. */
        public fun from(messages: List<ChatMessage>): ShoppingList {
            // В историю входят обычные сообщения, здесь нужны только операции списка.
            val rows = messages.filter { !it.deleted && it.shop != null }
            // Для каждой позиции сводим все доставленные и локальные действия.
            val items = rows.mapNotNull { it.shop }.groupBy { it.id }.values.mapNotNull(::resolve)
                .sortedWith(compareBy({ it.bought }, { it.name }, { it.id }))
            // Удалённая покупка уже скрыта, но её удаление тоже может ждать отправки.
            val pending = rows.filter { it.outgoing && it.delivery != MessageDelivery.SENT }
            return ShoppingList(
                items,
                pending.isNotEmpty(),
                pending.filter { it.delivery == MessageDelivery.FAILED }.map { it.id },
            )
        }

        /** Удаление имеет приоритет даже перед запоздалой правкой. */
        private fun resolve(changes: List<ShoppingChange>): ShoppingItem? {
            if (changes.none { it.rev == 1 } || changes.any { it.removed == true }) return null
            // Название и отметка выбираются независимо, каждое по своей последней версии.
            val name = changes.filter { it.name != null }.maxWithOrNull(order)?.name ?: return null
            val bought = changes.filter { it.bought != null }.maxWithOrNull(order)?.bought ?: false
            return ShoppingItem(changes.first().id, name, bought, changes.maxOf { it.rev })
        }
    }
}
