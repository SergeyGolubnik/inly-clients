/*
 * LiveLocationService.kt
 * Inly Android · Services · Геопозиция
 *
 * Что делает: отправка точки и трансляций с этого телефона: начать, остановить, что идёт сейчас.
 * Зачем: экран чата, баннер и уведомление показывают одно состояние и одну кнопку «Остановить» (C-0118).
 * Связи: реализация — LiveLocationController; слушают чат и LiveLocationForegroundService; на десктопе сервиса нет.
 */

package chat.inly.messenger.services.location

import chat.inly.messenger.services.messages.MessageFailure
import kotlinx.coroutines.flow.StateFlow

/** Геопозиция этого телефона. */
public interface LiveLocationService {
    /** Точки телефона: предпросмотр перед отправкой. */
    public val source: LocationSource

    /** Идущие трансляции; пусто — телефон ничего не передаёт. */
    public val running: StateFlow<List<LiveShare>>

    /** Разовая точка [fix] в чат [contactId]; [text] — запасной вид без координат. */
    public suspend fun send(contactId: String, text: String, fix: LocationFix): MessageFailure?

    /** Трансляция на [seconds] секунд в чат [contactId]; прежняя в этом чате останавливается. */
    public suspend fun start(contactId: String, text: String, fix: LocationFix, seconds: Int): MessageFailure?

    /** Остановить трансляцию [clientId]. */
    public fun stop(clientId: String)

    /** Остановить все. */
    public fun stopAll()

    /** Приложение на экране: продолжить начатое до перезапуска и дослать остановки. */
    public fun onForeground()
}
