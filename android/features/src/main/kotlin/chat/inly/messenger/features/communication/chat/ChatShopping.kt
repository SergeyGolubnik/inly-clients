/*
 * ChatShopping.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: открывает общий список и отправляет изменения только в свою группу.
 * Зачем: повтор сохраняет идентификаторы операций, в том числе для уже скрытых удалённых покупок.
 * Связи: ChatViewModel, ChatStateBuilder, MessagesService, ChatShoppingSheet.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.models.messages.ShoppingChange
import chat.inly.messenger.models.messages.ShoppingList
import kotlinx.coroutines.launch

/**
 * Действия листа покупок текущего чата.
 *
 * @property ctx состояние и зависимости этого чата.
 */
internal class ChatShopping(private val ctx: ChatContext) {
    /** Только участники обычной группы. Проверяем ещё раз в момент действия. */
    private fun available(): Boolean = ctx.env.messagesEnabled() &&
        ctx.deps.groups?.groups?.value.orEmpty().any { it.group.chatKey == ctx.contactId && !it.group.isChannel }

    /** Открыть список, если группа ещё доступна. */
    fun open() {
        if (available()) ctx.update { it.copy(shoppingOpen = true) }
    }

    /** Вернуться к переписке. */
    fun dismiss() {
        ctx.update { it.copy(shoppingOpen = false) }
    }

    /** Изменение сразу попадёт в историю и в очередь отправки, даже без сети. */
    fun change(change: ShoppingChange) {
        if (!available() || !change.valid) return
        ctx.scope.launch { ctx.deps.messages.changeShopping(ctx.contactId, change) }
    }

    /** Повторяем только неотправленные операции из этой группы. */
    fun retry() {
        // Отправленные и уже повторяемые операции пропускаем.
        val list = ShoppingList.from(ctx.deps.messages.state.value.messages(ctx.contactId))
        ctx.scope.launch {
            for (id in list.failedIds) {
                if (!available()) break
                ctx.deps.messages.retry(id, ctx.contactId)
            }
        }
    }
}
