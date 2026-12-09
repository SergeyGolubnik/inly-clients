/*
 * ChatPoll.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: опрос группы (C-0070, ADR-077): вопрос, варианты, режимы и голоса участников; считает итог.
 * Зачем: голоса — шифрованные сервисные сообщения, итог считает каждое устройство само (сервер голосов не видит).
 * Связи: поле ChatMessage.poll; голоса применяет MessagesStore; протокол — groups.md § «Опросы».
 */

package chat.inly.messenger.models.messages

/**
 * Голос участника.
 *
 * @property choices номера вариантов; пусто — голос отозван.
 * @property at `created_at` сервера сообщения-голоса (секунды Unix).
 * @property seq курсор ленты сообщения-голоса — второй ключ порядка.
 */
public data class PollBallot(val choices: List<Int>, val at: Long, val seq: Long) {
    /** Этот голос новее [other]: по `created_at`, затем по `seq`. */
    public fun newerThan(other: PollBallot): Boolean = at > other.at || (at == other.at && seq > other.seq)
}

/**
 * Опрос.
 *
 * @property question вопрос.
 * @property options варианты (2–10).
 * @property multi можно выбрать несколько.
 * @property anon анонимный: кто как голосовал, не показывается.
 * @property ballots последний голос каждого участника (`member_id` → голос).
 * @property closed автор закрыл опрос.
 */
public data class ChatPoll(
    val question: String,
    val options: List<String>,
    val multi: Boolean = false,
    val anon: Boolean = false,
    val ballots: Map<String, PollBallot> = emptyMap(),
    val closed: Boolean = false,
) {
    /** Число голосов за каждый вариант. */
    public val counts: List<Int>
        get() = options.indices.map { index -> ballots.values.count { index in it.choices } }

    /** Сколько участников проголосовало (отозванные не считаются). */
    public val voters: Int get() = ballots.values.count { it.choices.isNotEmpty() }

    /** Мой выбор; пусто — не голосовал или отозвал. */
    public fun choicesOf(memberId: String?): List<Int> = memberId?.let { ballots[it]?.choices }.orEmpty()

    /** Кто выбрал вариант [index]; в анонимном — пусто. */
    public fun votersOf(index: Int): List<String> =
        if (anon) emptyList() else ballots.filterValues { index in it.choices }.keys.sorted()

    /** Показывать итог участнику [memberId]: после своего голоса, после закрытия, автору [author] — всегда. */
    public fun showsResults(memberId: String?, author: Boolean): Boolean =
        author || closed || choicesOf(memberId).isNotEmpty()

    /** Номера [choices], годные для этого опроса: в пределах вариантов, без повторов, по порядку; одиночный — один. */
    public fun valid(choices: List<Int>): List<Int> {
        val clean = choices.filter { it in options.indices }.distinct().sorted()
        return if (multi) clean else clean.take(1)
    }

    /**
     * Опрос после голоса [ballot] участника [memberId]: закрытый не меняется; принимается только голос новее
     * прежнего; номера чистятся по [valid].
     */
    public fun voted(memberId: String, ballot: PollBallot): ChatPoll {
        if (closed) return this
        val old = ballots[memberId]
        if (old != null && !ballot.newerThan(old)) return this
        return copy(ballots = ballots + (memberId to ballot.copy(choices = valid(ballot.choices))))
    }

    /** Значения опроса. */
    public companion object {
        /** Наибольшая длина вопроса. */
        public const val MAX_QUESTION: Int = 255

        /** Наибольшая длина варианта. */
        public const val MAX_OPTION: Int = 100

        /** Наименьшее число вариантов. */
        public const val MIN_OPTIONS: Int = 2

        /** Наибольшее число вариантов. */
        public const val MAX_OPTIONS: Int = 10

        /** Префикс запасного текста опроса для старых сборок (groups.md). */
        public const val TEXT_PREFIX: String = "📊 "

        /** Опрос годен к отправке: вопрос и 2–10 непустых вариантов в пределах длины. */
        public fun isValid(question: String, options: List<String>): Boolean =
            question.isNotBlank() && question.trim().length <= MAX_QUESTION &&
                options.size in MIN_OPTIONS..MAX_OPTIONS &&
                options.all { it.isNotBlank() && it.trim().length <= MAX_OPTION }
    }
}

/**
 * Голос или закрытие опроса из ленты (сервисное `svc: "vote"` / `"poll_close"`).
 *
 * @property pollId id опроса.
 * @property memberId кто голосует (отправитель сообщения-голоса).
 * @property ballot голос; `null` — закрытие.
 */
public data class PollAction(val pollId: String, val memberId: String, val ballot: PollBallot?)
