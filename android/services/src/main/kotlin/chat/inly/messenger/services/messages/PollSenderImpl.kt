/*
 * PollSenderImpl.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: отправка опроса (как текст с полем `poll`), голоса и закрытия (сервисные `vote`/`poll_close` с `silent`).
 * Зачем: голос строки не даёт — после ответа сервера он сразу ложится в опрос с временем и курсором сервера.
 * Связи: PollSender; опрос уходит через MessageSenderImpl, итог — MessagesStore.applyPoll; шифр — SealedMessages.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.ChatPoll
import chat.inly.messenger.models.messages.PollAction
import chat.inly.messenger.models.messages.PollBallot
import chat.inly.messenger.services.backend.BackendResult

/**
 * Опросы групп.
 *
 * @property core общая основа сервиса.
 * @property sender отправка сообщений: опрос уходит как обычное.
 */
internal class PollSenderImpl(
    private val core: MessagesCore,
    private val sender: MessageSenderImpl,
) : PollSender {
    /** Опрос: сообщение с запасным текстом «📊 вопрос» и `poll`, дальше — как текст. */
    @Suppress("LongParameterList") // поля опроса groups.md § «Опросы»
    override suspend fun sendPoll(
        question: String,
        options: List<String>,
        multi: Boolean,
        anon: Boolean,
        contactId: String,
        deliverAt: Long?,
    ): MessageFailure? {
        val q = question.trim()
        val o = options.map(String::trim).filter(String::isNotEmpty)
        if (!GroupChat.isGroup(contactId) || !ChatPoll.isValid(q, o)) return null
        return sender.enqueue(contactId, ChatPoll.TEXT_PREFIX + q, ChatPoll(q, o, multi, anon), deliverAt)
    }

    /** Голос: сервисное `vote`; номера чистятся по опросу. */
    override suspend fun vote(
        contactId: String,
        pollId: String,
        choices: List<Int>,
        myMemberId: String,
    ): MessageFailure? {
        val target = open(contactId, pollId) ?: return null
        val clean = checkNotNull(target.poll).valid(choices)
        return send(target, clean) { at, seq -> PollAction(target.id, myMemberId, PollBallot(clean, at, seq)) }
    }

    /** Закрытие своего опроса: сервисное `poll_close`. */
    override suspend fun closePoll(contactId: String, pollId: String, myMemberId: String): MessageFailure? {
        val target = open(contactId, pollId)?.takeIf { it.outgoing } ?: return null
        return send(target, null) { _, _ -> PollAction(target.id, target.senderMemberId ?: myMemberId, null) }
    }

    /** Опрос [pollId], который ещё принимает голоса: не закрыт, не удалён, уже доставлен; иначе `null`. */
    private fun open(contactId: String, pollId: String): ChatMessage? =
        core.parts.store.message(contactId, pollId)
            ?.takeIf { it.poll?.closed == false && !it.deleted && !it.isUnsent }

    /** Шлёт голос ([choices]) или закрытие (`null`) опроса [target]; итог [action] от времени и курсора сервера. */
    private suspend fun send(
        target: ChatMessage,
        choices: List<Int>?,
        action: (Long, Long) -> PollAction,
    ): MessageFailure? {
        val request = OutgoingMessage(
            clientId = core.newClientId(),
            contactId = target.contactId,
            text = "",
            language = null,
            replyTo = null,
            forwarded = false,
            attachmentId = null,
            pollId = target.id,
            choices = choices,
        )
        return when (val reply = core.parts.backend.send(request)) {
            is BackendResult.Failure -> MessageFailure.from(reply.error)
            is BackendResult.Success -> {
                val sent = reply.value
                core.parts.store.applyPoll(target.contactId, action(sent.createdAt ?: core.now(), sent.seq ?: 0L))
                null
            }
        }
    }
}
