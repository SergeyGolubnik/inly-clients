/*
 * LiveLocationHost.kt
 * Inly Android · App · Геопозиция
 *
 * Что делает: держит службу геопозиции запущенной ровно столько, сколько идут трансляции этого телефона.
 * Зачем: начало, срок и любая причина остановки сходятся в одном состоянии (C-0118).
 * Связи: LiveLocationService (:services), LiveLocationForegroundService; создаёт AppContainer, окно — MainActivity.
 */

package chat.inly.messenger.app.location

import android.content.Context
import chat.inly.messenger.services.location.LiveLocationService
import chat.inly.messenger.services.location.LiveShare
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Связь трансляций и службы.
 *
 * @property context приложение.
 * @property location трансляции; `null` — отправки в сборке нет.
 */
class LiveLocationHost(private val context: Context, private val location: LiveLocationService?) {
    /** Следит за трансляциями в [scope]. */
    fun start(scope: CoroutineScope) {
        val service = location ?: return
        // Первое значение — пустое начало: останавливать ещё нечего.
        scope.launch { service.running.drop(1).collect(::show) }
    }

    /** Окно открыто: продолжаем начатое и возвращаем службу, если система её убирала. */
    fun onForeground() {
        val service = location ?: return
        service.onForeground()
        if (service.running.value.isNotEmpty()) show(service.running.value)
    }

    private fun show(shares: List<LiveShare>) {
        val last = shares.maxByOrNull(LiveShare::until)
        if (last == null) {
            LiveLocationForegroundService.stop(context)
        } else {
            LiveLocationForegroundService.start(context, last.until, last.contactId)
        }
    }
}
