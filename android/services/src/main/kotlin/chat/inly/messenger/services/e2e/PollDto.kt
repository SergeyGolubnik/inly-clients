/*
 * PollDto.kt
 * Inly Android · Services · E2E
 *
 * Что делает: опрос группы в шифрованном содержимом (`poll`) и в хранилище истории (с голосами) — C-0070, ADR-077.
 * Зачем: содержимое несёт только вопрос и варианты; голоса копит каждое устройство и хранит вместе с опросом.
 * Связи: E2eContent.poll; StoredMessage.poll и колонка `poll` (MessageRow); протокол — groups.md § «Опросы».
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.models.messages.ChatPoll
import chat.inly.messenger.models.messages.PollBallot
import kotlinx.serialization.Serializable

/**
 * Опрос в содержимом: `{q, o, multi, anon}`.
 *
 * @property q вопрос.
 * @property o варианты.
 * @property multi можно несколько.
 * @property anon анонимный.
 */
@Serializable
internal data class PollContentDto(
    val q: String,
    val o: List<String>,
    val multi: Boolean = false,
    val anon: Boolean = false,
) {
    /** Модель без голосов; кривой (пустой вопрос, вариантов не 2–10) — `null`, сообщение остаётся текстом. */
    fun model(): ChatPoll? =
        ChatPoll(q, o, multi, anon).takeIf { o.size in ChatPoll.MIN_OPTIONS..ChatPoll.MAX_OPTIONS && q.isNotBlank() }

    /** Преобразование из модели. */
    companion object {
        /** Содержимое по опросу [poll]. */
        fun of(poll: ChatPoll): PollContentDto = PollContentDto(poll.question, poll.options, poll.multi, poll.anon)
    }
}

/**
 * Голос в хранилище.
 *
 * @property c номера вариантов.
 * @property at `created_at` голоса.
 * @property seq курсор голоса.
 */
@Serializable
internal data class BallotDto(val c: List<Int>, val at: Long, val seq: Long)

/**
 * Опрос в хранилище истории: определение, голоса, закрыт ли.
 *
 * @property q вопрос.
 * @property o варианты.
 * @property multi можно несколько.
 * @property anon анонимный.
 * @property votes голоса по `member_id`.
 * @property closed закрыт автором.
 */
@Serializable
internal data class StoredPollDto(
    val q: String,
    val o: List<String>,
    val multi: Boolean = false,
    val anon: Boolean = false,
    val votes: Map<String, BallotDto> = emptyMap(),
    val closed: Boolean = false,
) {
    /** Модель опроса. */
    fun model(): ChatPoll = ChatPoll(
        question = q,
        options = o,
        multi = multi,
        anon = anon,
        ballots = votes.mapValues { (_, b) -> PollBallot(b.c, b.at, b.seq) },
        closed = closed,
    )

    /** Преобразование из модели. */
    companion object {
        /** Запись по опросу [poll]. */
        fun of(poll: ChatPoll): StoredPollDto = StoredPollDto(
            q = poll.question,
            o = poll.options,
            multi = poll.multi,
            anon = poll.anon,
            votes = poll.ballots.mapValues { (_, b) -> BallotDto(b.choices, b.at, b.seq) },
            closed = poll.closed,
        )
    }
}
