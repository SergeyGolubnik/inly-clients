/*
 * PeerPresence.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: «в сети» собеседника — онлайн сейчас и когда был в сети.
 * Зачем: шапка чата пишет «в сети» или «был(а) сегодня в 14:05»; `null` вместо значения — собеседник скрыт блоком или
 * выключенным «был(а) в сети» (взаимно).
 * Связи: приходит кадрами канала устройства (`hello`, `presence`); хранит MessagesState.
 */

package chat.inly.messenger.services.messages

/**
 * Присутствие собеседника.
 *
 * @property online собеседник в сети сейчас.
 * @property lastSeenAt когда был в сети, секунды Unix; `null` — не известно или скрыто.
 */
public data class PeerPresence(val online: Boolean, val lastSeenAt: Long? = null)
