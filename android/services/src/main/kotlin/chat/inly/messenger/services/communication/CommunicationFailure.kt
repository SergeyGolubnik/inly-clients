/*
 * CommunicationFailure.kt
 * Inly Android · Services · Общение
 *
 * Что делает: сводит отказы сервера «Общения» к причинам, для которых у приложения есть свои тексты.
 * Зачем: экраны выбирают текст по причине (`invite.error.*`), а не по HTTP-статусу; русский текст сервера
 * пользователю не показывается (API.md: `code` стабильный, `error` — для старых сборок).
 * Связи: создаёт `from(BackendError)`; показывают InviteDisplay и другие файлы Display в `presentation` фич.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import java.net.HttpURLConnection

/** Причина отказа операции «Общения». */
public enum class CommunicationFailure {
    /** Нет связи с сервером. */
    NETWORK,

    /** Приглашение своё: погасить его нельзя. */
    OWN_INVITE,

    /** Приглашение просрочено или уже погашено. */
    EXPIRED,

    /** Код, ссылка или контакт не найдены. */
    NOT_FOUND,

    /** Контакт добавить нельзя: собеседник недостижим (причина блока не называется). */
    UNREACHABLE,

    /** Слишком много запросов. */
    RATE_LIMITED,

    /** «Общение» выключено на сервере. */
    UNAVAILABLE,

    /** Фото не подошло серверу: не JPEG или слишком большое. */
    BAD_IMAGE,

    /** Любой другой отказ. */
    OTHER,
    ;

    /** Разбор отказа сервера. */
    public companion object {
        /** Причина по ошибке [error] клиента сервера. */
        internal fun from(error: BackendError): CommunicationFailure = when (error) {
            BackendError.Network -> NETWORK
            BackendError.Malformed -> OTHER
            is BackendError.Http -> fromHttp(error)
        }

        /** Причина по отказу сервера: код важнее статуса. */
        private fun fromHttp(error: BackendError.Http): CommunicationFailure = when (error.code) {
            BackendErrorCode.OWN_INVITE -> OWN_INVITE
            BackendErrorCode.INVITE_EXPIRED, BackendErrorCode.INVITE_USED -> EXPIRED
            BackendErrorCode.CALLEE_UNREACHABLE -> UNREACHABLE
            BackendErrorCode.RATE_LIMITED, BackendErrorCode.INVITES_LIMIT -> RATE_LIMITED
            BackendErrorCode.CALLS_OFF -> UNAVAILABLE
            BackendErrorCode.BAD_IMAGE, BackendErrorCode.IMAGE_TOO_LARGE -> BAD_IMAGE
            BackendErrorCode.NOT_FOUND -> NOT_FOUND
            else -> if (error.status == HttpURLConnection.HTTP_NOT_FOUND) NOT_FOUND else OTHER
        }
    }
}
