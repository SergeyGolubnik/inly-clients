/*
 * NoStubBackend.kt
 * Inly Android · Services · Магазинная сборка · Сервер-заглушка
 *
 * Что делает: сообщает графу сервисов, что заглушки сервера в этой сборке нет.
 * Зачем: код заглушки живёт только в отладочной сборке (`src/debug/…/stub/StubBackendTransport.kt`); в релизе режим
 * ServicesMode.STUB работает как боевой.
 * Связи: вызывает ServicesGraph.
 */

package chat.inly.messenger.services.stub

import chat.inly.messenger.services.backend.BackendTransport

/** Транспорт сервера-заглушки: в магазинной сборке его нет — функция с той же сигнатурой, что в отладочной. */
@Suppress("FunctionOnlyReturningConstant")
internal fun stubBackendTransport(@Suppress("UNUSED_PARAMETER") seedContact: Boolean): BackendTransport? = null
