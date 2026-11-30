/*
 * ChatMenuActions.kt
 * Inly Android · Общение · Чаты · Вид
 *
 * Что делает: собирает действия меню строки чата: закрепить, «Без звука», архив, удалить.
 * Зачем: меню собирается из одного значения, а не из четырёх лямбд подряд.
 * Связи: создаёт и читает ChatsListSection; лямбды приходят из ChatsScreen и ChatsViewModel.
 */

package chat.inly.messenger.features.communication.chats.views

/**
 * Действия меню чата; каждое получает id контакта.
 *
 * @property togglePin закрепить или открепить; `null` — в архиве закрепа нет.
 * @property toggleMute «Без звука» или «Со звуком».
 * @property toggleArchive «В архив» или «Из архива».
 * @property delete «Удалить» с вопросом.
 */
internal class ChatMenuActions(
    val togglePin: ((String) -> Unit)?,
    val toggleMute: (String) -> Unit,
    val toggleArchive: (String) -> Unit,
    val delete: (String) -> Unit,
)
