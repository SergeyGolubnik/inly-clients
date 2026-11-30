/*
 * MessageActions.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: действия с сообщением: изменить, удалить у себя и у всех, реакция, закреп.
 * Зачем: экран чата только пересылает намерения; изменить и удалить у всех можно только своё и в любой момент
 * (вопрос 25 iOS).
 * Связи: реализует MessageActionsImpl; входит в MessagesService.
 */

package chat.inly.messenger.services.messages

/** Действия с сообщением. Результат `null` — готово, иначе причина отказа. */
public interface MessageActions {
    /** Меняет текст своего отправленного сообщения [messageId]. */
    public suspend fun edit(messageId: String, contactId: String, text: String): MessageFailure?

    /** Удаляет сообщение только у себя (в том числе «не отправлено»). */
    public fun deleteForMe(messageId: String, contactId: String)

    /** Удаляет своё отправленное сообщение у всех. */
    public suspend fun deleteForEveryone(messageId: String, contactId: String): MessageFailure?

    /** Реакция [emoji]: та же ещё раз — снять; при отказе сервера возвращается прежняя. */
    public suspend fun react(messageId: String, contactId: String, emoji: String)

    /** Закрепляет или открепляет сообщение: закреп общий для пары; на телефоне стоит сразу, сервер — следом. */
    public suspend fun pin(messageId: String, contactId: String, pinned: Boolean)

    /** Снимает все закрепы чата [contactId] (C-0056): на телефоне сразу, сервер — следом. */
    public suspend fun unpinAll(contactId: String)
}
