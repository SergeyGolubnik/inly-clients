/*
 * MessagesRuntime.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: живое состояние сообщений, которого нет в истории: кто печатает, кто в сети, идёт ли синхронизация.
 * Зачем: история лежит в MessagesStore, а это — память процесса; вместе они дают MessagesState.
 * Связи: хранит MessagesCore; меняет MessagesSyncer.
 */

package chat.inly.messenger.services.messages

/**
 * Живое состояние.
 *
 * @property typing контакты, которые печатают.
 * @property presence «в сети» контактов.
 * @property isSyncing идёт синхронизация.
 */
internal data class MessagesRuntime(
    val typing: Set<String> = emptySet(),
    val presence: Map<String, PeerPresence> = emptyMap(),
    val isSyncing: Boolean = false,
)
