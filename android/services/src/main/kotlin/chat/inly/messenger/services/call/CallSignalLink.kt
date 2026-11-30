/*
 * CallSignalLink.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: состояние соединения с реле: закрыто, подключаемся, на связи, переподключаемся, сервер отказал.
 * Зачем: обрыв сокета не рвёт звонок — экран показывает «Связь восстанавливается», а отказ сервера (код 4xxx) или
 * исчерпанные 30 с — конец звонка.
 * Связи: отдаёт CallSignalClient; читает LiveCallEngine. Аналог на iOS — CallSignalClient.Link.
 */

package chat.inly.messenger.services.call

/** Состояние соединения с реле. */
internal sealed interface CallSignalLink {
    /** Не подключались или закрыто нами. */
    data object Closed : CallSignalLink

    /** Подключаемся в первый раз. */
    data object Connecting : CallSignalLink

    /** На связи. */
    data object Open : CallSignalLink

    /** Переподключаемся после обрыва. */
    data object Reconnecting : CallSignalLink

    /**
     * Сервер отказал (код закрытия 4xxx или 1000) либо время переподключения вышло — повторов не будет.
     *
     * @property code код закрытия WebSocket.
     */
    data class Refused(val code: Int) : CallSignalLink
}
