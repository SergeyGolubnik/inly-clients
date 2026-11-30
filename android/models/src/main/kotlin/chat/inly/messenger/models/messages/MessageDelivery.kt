/*
 * MessageDelivery.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: состояние своего сообщения на пути к серверу: отправляется, принято, не отправлено.
 * Зачем: пузырь показывает часы, галочку или «Не отправлено · Повторить»; повтор идёт тем же `client_id`, поэтому
 * сервер не дублирует сообщение.
 * Связи: поле ChatMessage; меняет MessagesService; аналог на iOS — ChatMessage.Delivery.
 */

package chat.inly.messenger.models.messages

/** Состояние отправки своего сообщения. */
public enum class MessageDelivery {
    /** Отправляется: ответа сервера ещё нет. */
    SENDING,

    /** Сервер принял. */
    SENT,

    /** Не отправлено: причина — `failureCode` сообщения. */
    FAILED,
}
