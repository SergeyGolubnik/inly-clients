/*
 * CallFailure.kt
 * Inly Android · Models · Звонки
 *
 * Что делает: отказ до или во время набора — по стабильному `code` сервера (GlassesVoice `backend/API.md`) и местные
 * причины (нет микрофона, нет согласия, нет сети).
 * Зачем: у каждого кода отказа — свой понятный текст (ERR-0214/0263 iOS), а не «Что-то пошло не так»: экран выбирает
 * текст и кнопку («Позвонить без перевода», «Открыть настройки») по причине, а не по статусу.
 * Связи: создаёт HttpCallBackend (`from`) и CallService; показывает CallFailureDisplay в :features.
 * Аналог на iOS — CallFailure.swift.
 */

package chat.inly.messenger.models.call

/** Отказ звонка. */
public sealed interface CallFailure {
    /** Звонки выключены на сервере (`calls_off`). */
    public data object CallsOff : CallFailure

    /** Денег нет на перевод (`balance_empty`). */
    public data object BalanceEmpty : CallFailure

    /** Денег мало на перевод — можно позвонить без перевода (`balance_low`). */
    public data object BalanceLow : CallFailure

    /** Перевод на этот язык в звонках недоступен (`language_unavailable`). */
    public data object LanguageUnavailable : CallFailure

    /** Дозвониться нельзя (`callee_unreachable`); блок не называется. */
    public data object Unreachable : CallFailure

    /** Собеседник уже в звонке (`call_busy`). */
    public data object Busy : CallFailure

    /** У этого телефона уже идёт звонок (`caller_busy`). */
    public data object CallerBusy : CallFailure

    /**
     * Сервер на пределе ёмкости (`server_busy`).
     *
     * @property retryAfterSeconds через сколько секунд повторить.
     */
    public data class ServerBusy(val retryAfterSeconds: Int) : CallFailure

    /**
     * Слишком много звонков за час (`too_many_calls`).
     *
     * @property retryAfterSeconds через сколько секунд повторить.
     */
    public data class TooManyCalls(val retryAfterSeconds: Int) : CallFailure

    /**
     * Защита бесплатных звонков или трафика (`free_call_limit`, `traffic_limit`).
     *
     * @property retryAfterSeconds через сколько секунд повторить.
     */
    public data class FreeLimit(val retryAfterSeconds: Int) : CallFailure

    /** Ссылка или приглашение больше не действует (`invite_expired`, `invite_used`). */
    public data object LinkExpired : CallFailure

    /** Звонок уже закончился (`call_ended`). */
    public data object CallEnded : CallFailure

    /** Дневной потолок бесплатного расхода (`free_daily_cap`). */
    public data object FreeDailyCap : CallFailure

    /** В звонке уже открыто три сессии перевода (`call_group_full`, 409). */
    public data object GroupFull : CallFailure

    /** Нет разрешения на микрофон. */
    public data object MicrophoneDenied : CallFailure

    /** Нет согласия на облачный ИИ: платный (переводной) звонок не начат (ERR-0111 iOS). */
    public data object ConsentRequired : CallFailure

    /** Нет разрешения на уведомления: «Проверить входящий звонок» не дойдёт (ERR-0263 iOS). */
    public data object NotificationsOff : CallFailure

    /** Нет сети или сервер не ответил. */
    public data object Network : CallFailure

    /**
     * Другой отказ сервера.
     *
     * @property code код отказа или `http_<статус>`.
     * @property status HTTP-статус.
     */
    public data class Server(val code: String, val status: Int) : CallFailure

    /** Отказ из-за баланса: на экране — «Позвонить без перевода». */
    public val isBalance: Boolean
        get() = this == BalanceEmpty || this == BalanceLow

    /** Разбор отказа сервера. */
    public companion object {
        /** Пауза до повтора по умолчанию, секунд. */
        private const val DEFAULT_RETRY_SECONDS = 60

        /**
         * Отказ без параметров по коду сервера; `null` — код с параметром или неизвестный. Не таблица в статике:
         * объекты
         * отказов и их интерфейс инициализируют друг друга, и таблица получила бы пустые значения.
         */
        private fun fixed(code: String?): CallFailure? = when (code) {
            "calls_off" -> CallsOff
            "balance_empty" -> BalanceEmpty
            "balance_low" -> BalanceLow
            "language_unavailable" -> LanguageUnavailable
            "callee_unreachable" -> Unreachable
            "call_busy" -> Busy
            "caller_busy" -> CallerBusy
            "invite_expired", "invite_used" -> LinkExpired
            "call_ended" -> CallEnded
            "free_daily_cap" -> FreeDailyCap
            "call_group_full" -> GroupFull
            else -> null
        }

        /** Отказ по ответу сервера: статус, `code` и `retry_after_s`. */
        public fun from(status: Int, code: String?, retryAfterSeconds: Int?): CallFailure {
            // Через сколько повторить (по умолчанию — минута).
            val after = retryAfterSeconds ?: DEFAULT_RETRY_SECONDS
            return fixed(code) ?: when (code) {
                "server_busy" -> ServerBusy(after)
                "too_many_calls" -> TooManyCalls(after)
                "free_call_limit", "traffic_limit" -> FreeLimit(after)
                else -> Server(code ?: "http_$status", status)
            }
        }
    }
}
