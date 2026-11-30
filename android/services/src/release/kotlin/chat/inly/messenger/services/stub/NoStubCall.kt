/*
 * NoStubCall.kt
 * Inly Android · Services · Магазинная сборка · Сервер-заглушка
 *
 * Что делает: сообщает графу сервисов, что реле-заглушки в этой сборке нет.
 * Зачем: код заглушки звонков живёт только в отладочной сборке (`src/debug/…/stub/StubCallSignalTransport.kt`); в
 * релизе режим ServicesMode.STUB работает как боевой.
 * Связи: вызывает ServicesGraph.
 */

package chat.inly.messenger.services.stub

import chat.inly.messenger.services.call.CallSignalTransport

/** Сокет реле-заглушки: в магазинной сборке его нет — функция с той же сигнатурой, что в отладочной. */
@Suppress("FunctionOnlyReturningConstant")
internal fun stubCallSignalTransport(): (() -> CallSignalTransport)? = null
