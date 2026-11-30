/*
 * CallEndReason.kt
 * Inly Android · Models · Звонки
 *
 * Что делает: перечисляет, почему звонок закончился: причины сервера (`end_reason`, GlassesVoice `backend/API.md`
 * «Звонки») и местные (ошибка приложения).
 * Зачем: экран «Звонок завершён» выбирает текст и кнопку («Перезвонить», «Перезвонить по той же ссылке») по причине,
 * а не по строке сервера.
 * Связи: разбирает CallSignal в :services; показывает CallEndedDisplay в :features. Аналог на iOS —
 * CallEndReason.swift.
 */

package chat.inly.messenger.models.call

/**
 * Причина конца звонка.
 *
 * @property raw значение поля `reason` / `end_reason` сервера.
 */
public enum class CallEndReason(public val raw: String) {
    /** Положил звонящий. */
    HANGUP_CALLER("hangup_caller"),

    /** Положил собеседник. */
    HANGUP_CALLEE("hangup_callee"),

    /** Собеседник отклонил. */
    DECLINED("declined"),

    /** Никто не ответил за время вызова. */
    RING_TIMEOUT("ring_timeout"),

    /** Собеседник не открыл ссылку (ссылка ещё действует). */
    WAIT_TIMEOUT("wait_timeout"),

    /** Звонящий отменил до ответа. */
    CANCELLED("cancelled"),

    /** Собеседник занят. */
    BUSY("busy"),

    /** Звонок закончил блок. */
    BLOCKED("blocked"),

    /** Дозвониться нельзя. */
    UNREACHABLE("unreachable"),

    /** Баланс кончился, а без перевода продолжить нельзя. */
    BALANCE_EMPTY("balance_empty"),

    /** Защита бесплатных звонков. */
    FREE_LIMIT("free_limit"),

    /** Антибот по трафику реле. */
    TRAFFIC_LIMIT("traffic_limit"),

    /** Технический предел длительности. */
    MAX_DURATION("max_duration"),

    /** Связь потеряна и не восстановилась. */
    LOST_CONNECTION("lost_connection"),

    /** Сервер перезапускался. */
    SERVER_SHUTDOWN("server_shutdown"),

    /** Ошибка сервера или приложения. */
    ERROR("error"),

    /** Входящий принят на другом устройстве учётной записи (C-0040, ADR-055). */
    ANSWERED_ELSEWHERE("answered_elsewhere"),
    ;

    /** После такой причины звонящий может перезвонить по той же ссылке. */
    public val allowsRecallByLink: Boolean
        get() = this == LOST_CONNECTION || this == WAIT_TIMEOUT

    /** Разбор причины сервера. */
    public companion object {
        /** Причина по строке сервера; неизвестная или пустая — [ERROR]. */
        public fun fromServer(value: String?): CallEndReason = entries.firstOrNull { it.raw == value } ?: ERROR
    }
}
