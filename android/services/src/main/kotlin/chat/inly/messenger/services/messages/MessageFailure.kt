/*
 * MessageFailure.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: сводит отказы сообщений и вложений к причинам, для которых у приложения есть свои тексты: блок,
 * собеседнику нужно обновить приложение, контакт удалил данные, модерация, длина, частота, вложение слишком большое
 * или не того типа, сеть.
 * Зачем: чат выбирает текст по причине (`chat_failure_*`, `chat_attach_failure*`), а не по HTTP-статусу; русский
 * текст сервера пользователю не показывается (API.md: `code` стабильный, `error` — для старых сборок). Код причины
 * хранится в сообщении (`failureCode`), чтобы «не отправлено» пережило перезапуск.
 * Связи: создаёт `from(BackendError)` и `fromCode(String?)`; пользуются BackendMessagesService и ChatFailureDisplay;
 * аналог на iOS — MessageFailure.swift.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode

/**
 * Причина отказа сообщения или вложения.
 *
 * @property code стабильный код: для журнала, аналитики и поля `failureCode` сообщения.
 */
public enum class MessageFailure(public val code: String) {
    /** Сообщения выключены на сервере. */
    MESSAGES_OFF("messages_off"),

    /** Денег на перевод нет. */
    BALANCE_EMPTY("balance_empty"),

    /** Я заблокировал собеседника. */
    PEER_BLOCKED("peer_blocked"),

    /** Собеседнику нужно обновить Inly. */
    PEER_OUTDATED("peer_outdated"),

    /** Собеседник удалил свои данные. */
    PEER_DELETED("peer_deleted"),

    /** Модерация не пропустила сообщение. */
    REJECTED("message_rejected"),

    /** Сообщение слишком длинное. */
    TOO_LONG("message_too_long"),

    /** Слишком много сообщений подряд. */
    TOO_MANY("too_many_messages"),

    /** Внешний сервис на стороне сервера не ответил (`upstream`). */
    UPSTREAM("upstream"),

    /** Сообщение или контакт не найдены. */
    NOT_FOUND("not_found"),

    /** Нет связи с сервером. */
    NETWORK("network"),

    /** Вложение больше предела сервера. */
    ATTACHMENT_TOO_LARGE("attachment_too_large"),

    /** Тип вложения не разрешён или не совпал с сигнатурой. */
    ATTACHMENT_TYPE("attachment_type"),

    /** Фото не прошло модерацию. */
    ATTACHMENT_REJECTED("attachment_rejected"),

    /** Суточная квота вложений исчерпана или место на сервере кончилось. */
    ATTACHMENTS_QUOTA("attachments_quota"),

    /** Файла вложения нет на телефоне (его очистили). */
    ATTACHMENT_MISSING("attachment_missing"),

    /** Сервер принял не все части файла. */
    ATTACHMENT_INCOMPLETE("attachment_incomplete"),

    /** Файл уже стёрт на сервере. */
    ATTACHMENT_GONE("attachment_gone"),

    /** Время отложенного вне окна сервера (C-0069). */
    BAD_DELIVER_AT("bad_deliver_at"),

    /** Отложенное уже отправлено (C-0069). */
    ALREADY_DELIVERED("already_delivered"),

    /** Любой другой отказ. */
    SERVER("server"),
    ;

    /** Повтор той же отправки может пройти (сеть, частота, сбой сервера) — в отличие от блока или модерации. */
    public val isRetryable: Boolean
        get() = when (this) {
            NETWORK, TOO_MANY, UPSTREAM, SERVER, MESSAGES_OFF -> true
            else -> false
        }

    /** Разбор отказов. */
    public companion object {
        /** Причина по ошибке [error] клиента сервера. */
        internal fun from(error: BackendError): MessageFailure = when (error) {
            BackendError.Network -> NETWORK
            BackendError.Malformed -> SERVER
            is BackendError.Http -> fromHttp(error)
        }

        /** Причина по сохранённому коду; незнакомый код — [SERVER]. */
        public fun fromCode(code: String?): MessageFailure = entries.firstOrNull { it.code == code } ?: SERVER

        /** Причина по отказу сервера: код важнее статуса; незнакомый код — [SERVER]. */
        private fun fromHttp(error: BackendError.Http): MessageFailure = BY_CODE[error.code] ?: SERVER

        /** Причины по кодам отказов сервера. */
        private val BY_CODE: Map<BackendErrorCode, MessageFailure> = mapOf(
            BackendErrorCode.MESSAGES_OFF to MESSAGES_OFF,
            BackendErrorCode.BALANCE_EMPTY to BALANCE_EMPTY,
            BackendErrorCode.BALANCE_LOW to BALANCE_EMPTY,
            BackendErrorCode.PEER_BLOCKED to PEER_BLOCKED,
            BackendErrorCode.PEER_OUTDATED to PEER_OUTDATED,
            BackendErrorCode.PEER_DELETED to PEER_DELETED,
            BackendErrorCode.MESSAGE_REJECTED to REJECTED,
            BackendErrorCode.MESSAGE_TOO_LONG to TOO_LONG,
            BackendErrorCode.BAD_DELIVER_AT to BAD_DELIVER_AT,
            BackendErrorCode.ALREADY_DELIVERED to ALREADY_DELIVERED,
            BackendErrorCode.TOO_MANY_MESSAGES to TOO_MANY,
            BackendErrorCode.RATE_LIMITED to TOO_MANY,
            BackendErrorCode.UPSTREAM to UPSTREAM,
            BackendErrorCode.NOT_FOUND to NOT_FOUND,
            BackendErrorCode.ATTACHMENT_TOO_LARGE to ATTACHMENT_TOO_LARGE,
            BackendErrorCode.ATTACHMENT_TYPE to ATTACHMENT_TYPE,
            BackendErrorCode.ATTACHMENT_REJECTED to ATTACHMENT_REJECTED,
            BackendErrorCode.ATTACHMENTS_QUOTA to ATTACHMENTS_QUOTA,
            BackendErrorCode.STORAGE_FULL to ATTACHMENTS_QUOTA,
            BackendErrorCode.ATTACHMENT_GONE to ATTACHMENT_GONE,
        )
    }
}
