/*
 * CallSystemListener.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: события системного звонка для движка: «Ответить» на экране блокировки или в уведомлении, «Завершить» /
 * «Отклонить» (в том числе кнопкой гарнитуры), удержание (входящий сотовый).
 * Зачем: под Telecom кнопки гарнитуры и экрана блокировки не проходят мимо движка и не завершают звонок дважды.
 * Связи: реализует CallSystemEvents; вызывает TelecomCallSystem (:app).
 */

package chat.inly.messenger.services.call

/** События системного звонка. */
public interface CallSystemListener {
    /** «Ответить» вызову [key]. */
    public fun onAnswer(key: String)

    /** «Завершить» или «Отклонить» вызов [key]. */
    public fun onDisconnect(key: String)

    /** Система поставила вызов [key] на удержание или сняла. */
    public fun onHold(key: String, onHold: Boolean)
}
