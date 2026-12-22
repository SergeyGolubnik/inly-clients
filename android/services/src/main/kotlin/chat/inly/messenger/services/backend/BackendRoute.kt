/*
 * BackendRoute.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: выделяет отдельный пул HTTP для последовательных запросов после смены сети.
 * Зачем: исправный с точки зрения OkHttp сокет может остаться на старом интерфейсе.
 * Связи: GroupCallLease задаёт контекст сверки и выхода, OkHttpBackendTransport выбирает клиент.
 */

package chat.inly.messenger.services.backend

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** Свой пул после смены сети. Не закрывает сокеты чатов и не берёт из них старое HTTP/2-соединение. */
internal class BackendRoute : AbstractCoroutineContextElement(Key) {
    /** Потомок сохраняет настройки и диспетчер общего клиента. */
    private var routed: OkHttpClient? = null

    /** Один клиент на этой сети, даже если выход совпал с запуском первой сверки. */
    @Synchronized
    fun client(base: OkHttpClient): OkHttpClient =
        routed ?: base.newBuilder().connectionPool(ConnectionPool()).build().also { routed = it }

    /** Ключ только для корутин с явно выделенным маршрутом. */
    companion object Key : CoroutineContext.Key<BackendRoute>
}
