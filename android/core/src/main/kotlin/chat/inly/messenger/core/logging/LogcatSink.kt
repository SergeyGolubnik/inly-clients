/*
 * LogcatSink.kt
 * Inly Android · Core · Журнал
 *
 * Что делает: пишет события журнала в Logcat.
 * Зачем: в отладочной сборке журнал читается с компьютера командой `adb logcat -s Inly`.
 * Связи: подключает InlyApplication только в отладочной сборке; реализует LogSink.
 */

package chat.inly.messenger.core.logging

import android.util.Log

/** Приёмник журнала для отладки. */
public class LogcatSink : LogSink {
    /** Пишет событие в Logcat уровнем INFO под меткой [TAG]. */
    override fun write(message: String) {
        Log.i(TAG, message)
    }

    /** Константы приёмника. */
    public companion object {
        /** Метка Logcat, по которой отбираются события приложения. */
        public const val TAG: String = "Inly"
    }
}
