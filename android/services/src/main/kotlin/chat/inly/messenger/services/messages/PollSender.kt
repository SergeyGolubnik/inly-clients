/*
 * PollSender.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: опросы в группах (C-0070, ADR-077): отправить опрос, проголосовать или отозвать голос, закрыть свой.
 * Зачем: голос и закрытие — тихие сервисные сообщения (`silent`): строки в ленте нет, итог считает устройство.
 * Связи: часть MessagesService; реализация — PollSenderImpl; протокол — groups.md § «Опросы».
 */

package chat.inly.messenger.services.messages

/** Опросы групп. */
public interface PollSender {
    /**
     * Опрос в группе [contactId]: [question] и 2–10 вариантов [options]; [multi] — можно несколько, [anon] — без имён
     * проголосовавших; [deliverAt] — отложить (C-0069). Кривой опрос и опрос в личном чате не отправляются.
     */
    @Suppress("LongParameterList") // поля опроса groups.md § «Опросы»
    public suspend fun sendPoll(
        question: String,
        options: List<String>,
        multi: Boolean,
        anon: Boolean,
        contactId: String,
        deliverAt: Long? = null,
    ): MessageFailure? = null

    /**
     * Голос в опросе [pollId] группы [contactId]: номера вариантов [choices] (пусто — отозвать); [myMemberId] — мой
     * участник группы. Итог меняется после ответа сервера.
     */
    public suspend fun vote(
        contactId: String,
        pollId: String,
        choices: List<Int>,
        myMemberId: String,
    ): MessageFailure? = null

    /** Закрывает свой опрос [pollId]: голоса больше не принимаются ни на одном устройстве. */
    public suspend fun closePoll(contactId: String, pollId: String, myMemberId: String): MessageFailure? = null
}
