/*
 * AppLogTest.kt
 * Inly Android · Core · Тесты журнала
 *
 * Что делает: проверяет, что журнал раздаёт события приёмникам и перестаёт писать в отключённый.
 * Зачем: на журнале держится разбор всех прогонов на телефоне.
 * Связи: проверяет AppLog и LogSink.
 */

package chat.inly.messenger.core.logging

import org.junit.Assert.assertEquals
import org.junit.Test

/** Тесты журнала приложения. */
class AppLogTest {
    /** Событие доходит до подключённого приёмника, а после отключения — нет. */
    @Test
    fun noteReachesInstalledSinkOnly() {
        // Дано: приёмник, который запоминает всё, что до него дошло.
        val received = mutableListOf<String>()
        val sink = LogSink { message -> received.add(message) }

        // Когда: одно событие записано при подключённом приёмнике, второе — после отключения.
        AppLog.install(sink)
        AppLog.note("first")
        AppLog.remove(sink)
        AppLog.note("second")

        // Тогда: дошло только первое.
        assertEquals(listOf("first"), received)
    }

    /** Один и тот же приёмник, подключённый дважды, получает событие один раз. */
    @Test
    fun sinkInstalledTwiceReceivesOnce() {
        // Дано: приёмник, который запоминает всё, что до него дошло.
        val received = mutableListOf<String>()
        val sink = LogSink { message -> received.add(message) }

        // Когда: приёмник подключён дважды и записано одно событие.
        AppLog.install(sink)
        AppLog.install(sink)
        AppLog.note("once")
        AppLog.remove(sink)

        // Тогда: событие пришло один раз.
        assertEquals(listOf("once"), received)
    }
}
