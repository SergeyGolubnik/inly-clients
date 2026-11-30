/*
 * CommunicationResult.kt
 * Inly Android · Services · Общение
 *
 * Что делает: итог операции «Общения» — значение или причина отказа.
 * Зачем: экраны не разбирают HTTP и исключения: у отказа есть причина с готовым текстом.
 * Связи: возвращает CommunicationService и AvatarService; причины — CommunicationFailure.
 */

package chat.inly.messenger.services.communication

/** Итог операции «Общения». */
public sealed interface CommunicationResult<out T> {
    /**
     * Операция удалась.
     *
     * @property value результат.
     */
    public data class Done<T>(val value: T) : CommunicationResult<T>

    /**
     * Операция не удалась.
     *
     * @property failure причина.
     */
    public data class Failed(val failure: CommunicationFailure) : CommunicationResult<Nothing>
}
