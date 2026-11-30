/*
 * MessageOutcome.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: итог внутренней операции сообщений — значение или причина отказа (MessageFailure).
 * Зачем: загрузка файла и скачивание возвращают итог, а не бросают исключения: вызывающий код
 * обязан разобрать оба исхода и записать причину в сообщение.
 * Связи: возвращают AttachmentUploader и AttachmentTransfersImpl; аналог на iOS — throws
 * MessageFailure.
 */

package chat.inly.messenger.services.messages

/** Итог операции сообщений. */
internal sealed interface MessageOutcome<out T> {
    /**
     * Удалось.
     *
     * @property value результат.
     */
    data class Ok<T>(val value: T) : MessageOutcome<T>

    /**
     * Не удалось.
     *
     * @property failure причина.
     */
    data class Fail(val failure: MessageFailure) : MessageOutcome<Nothing>
}
