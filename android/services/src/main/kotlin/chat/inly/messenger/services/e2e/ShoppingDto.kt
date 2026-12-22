/*
 * ShoppingDto.kt
 * Inly Android · Services · E2E
 *
 * Что делает: единый формат изменения для конверта, очереди и переноса истории.
 * Зачем: повтор и новое устройство должны получить те же id, op и rev (ADR-098).
 * Связи: ShoppingChange, зашифрованные сообщения, локальный архив и пакет истории.
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.models.messages.ShoppingChange
import kotlinx.serialization.Serializable

/**
 * Изменение из groups.md. Удалённое поле и false различаются.
 *
 * @property id идентификатор позиции.
 * @property op идентификатор действия.
 * @property rev логическая версия позиции.
 * @property name новое название.
 * @property bought куплено или снова нужно.
 * @property removed признак удаления.
 */
@Serializable
public data class ShoppingDto(
    val id: String,
    val op: String,
    val rev: Int,
    val name: String? = null,
    val bought: Boolean? = null,
    val removed: Boolean? = null,
) {
    /** Только проверенная операция попадает в историю. */
    public fun model(): ShoppingChange? =
        ShoppingChange(id, op, rev, name?.trim(), bought, removed).takeIf { it.valid }

    /** Преобразование из модели. */
    public companion object {
        /** Поля не пересоздаются при повторе. */
        public fun of(change: ShoppingChange): ShoppingDto =
            ShoppingDto(change.id, change.op, change.rev, change.name, change.bought, change.removed)
    }
}
