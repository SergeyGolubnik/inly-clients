/*
 * AppLog.kt
 * Inly Android · Core · Журнал
 *
 * Что делает: принимает события приложения по-русски и раздаёт их подключённым приёмникам (Logcat, сервер).
 * Зачем: один журнал на всё приложение, как AppLog на iOS; по нему читается, что происходило на телефоне.
 * Связи: пишут все модули; приёмники (LogSink) подключает InlyApplication.
 */

package chat.inly.messenger.core.logging

import java.util.concurrent.CopyOnWriteArrayList

/**
 * Журнал приложения — единственный синглтон с состоянием (.tech/conventions.md §3).
 *
 * Пишутся события, а не шаги кода. Телефоны, токены, тексты пользователя и ключи писать нельзя (урок UndMe).
 */
public object AppLog {
    /** Подключённые приёмники; список потокобезопасный, потому что события приходят и со звуковых потоков. */
    private val sinks = CopyOnWriteArrayList<LogSink>()

    /** Подключает приёмник; повторное подключение того же приёмника ничего не меняет. */
    public fun install(sink: LogSink) {
        sinks.addIfAbsent(sink)
    }

    /** Отключает приёмник; нужно тестам, чтобы не оставлять следов друг другу. */
    public fun remove(sink: LogSink) {
        sinks.remove(sink)
    }

    /** Записывает событие во все приёмники. */
    public fun note(message: String) {
        for (sink in sinks) {
            sink.write(message)
        }
    }
}
