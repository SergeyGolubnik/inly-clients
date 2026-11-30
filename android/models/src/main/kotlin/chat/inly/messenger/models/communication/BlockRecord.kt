/*
 * BlockRecord.kt
 * Inly Android · Models · Общение
 *
 * Что делает: описывает запись «Заблокированных» с сервера (`GET /v1/blocks`): контакт или гость по ссылке.
 * Зачем: блок живёт на сервере (переживает переустановку, действует для ссылок, политика UGC Google Play);
 * экран «Заблокированные» показывает и гостей на 24 часа.
 * Связи: создаёт DTO сервера (:services, BlockDto); показывает экран «Заблокированные».
 * Аналог на iOS — BlockRecord.swift.
 */

package chat.inly.messenger.models.communication

/**
 * Запись блока.
 *
 * @property id идентификатор блока; по нему блок снимается.
 * @property kind кого заблокировали.
 * @property contactId контакт, если блок контакта.
 * @property createdAt когда заблокировали, секунды Unix.
 * @property expiresAt до какого времени действует блок гостя, секунды Unix; `null` — бессрочно.
 */
public data class BlockRecord(
    val id: String,
    val kind: BlockKind,
    val contactId: String? = null,
    val createdAt: Long? = null,
    val expiresAt: Long? = null,
)
