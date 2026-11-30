/*
 * LogSink.kt
 * Inly Android · Core · Журнал
 *
 * Что делает: описывает приёмник журнала — место, куда уходит событие.
 * Зачем: в отладке события идут в Logcat, в релизе — пачками на сервер; AppLog об этом не знает.
 * Связи: реализации — LogcatSink (отладка) и LogReporter в :services (релиз, с Фазы 2); подключает InlyApplication.
 */

package chat.inly.messenger.core.logging

/** Приёмник журнала. */
public fun interface LogSink {
    /** Принимает одно событие; вызывается с любого потока, поэтому не должен блокировать его надолго. */
    public fun write(message: String)
}
