/*
 * DefaultDispatcherProvider.kt
 * Inly Android · Core · Утилиты
 *
 * Что делает: отдаёт стандартные диспетчеры корутин.
 * Зачем: единственное место, где названы Dispatchers.*; остальной код получает их через DispatcherProvider.
 * Связи: создаёт AppContainer.
 */

package chat.inly.messenger.core.util

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Диспетчеры боевого приложения.
 *
 * @property main главный поток Android.
 * @property default общий пул вычислений.
 * @property io пул блокирующего ввода-вывода.
 */
public class DefaultDispatcherProvider(
    override val main: CoroutineDispatcher = Dispatchers.Main,
    override val default: CoroutineDispatcher = Dispatchers.Default,
    override val io: CoroutineDispatcher = Dispatchers.IO,
) : DispatcherProvider
