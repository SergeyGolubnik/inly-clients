/*
 * NoStubDeviceChannel.kt
 * Inly Android · Services · Магазинная сборка
 *
 * Что делает: заменяет сокет канала устройства сервера-заглушки пустым значением.
 * Зачем: в магазинной сборке заглушек нет, а ServicesGraph вызывает функцию с той же сигнатурой, что в отладочной.
 * Связи: пара к debug/…/StubDeviceChannelTransport.kt; пользуется MessagesGraph.
 */

package chat.inly.messenger.services.stub

import chat.inly.messenger.services.messages.DeviceChannelTransport

/** Сокет канала устройства заглушки: в магазинной сборке его нет — функция с той же сигнатурой, что в отладочной. */
@Suppress("FunctionOnlyReturningConstant")
internal fun stubDeviceChannelTransport(): DeviceChannelTransport? = null
