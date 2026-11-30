/*
 * FakeDispatcherProvider.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: отдаёт один тестовый диспетчер вместо трёх боевых.
 * Зачем: корутины проверяемого кода идут на диспетчере теста, и тест управляет их временем.
 * Связи: подменяет DispatcherProvider из :core.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.core.util.DispatcherProvider
import kotlinx.coroutines.CoroutineDispatcher

/**
 * Диспетчеры для тестов.
 *
 * @param dispatcher диспетчер теста; он становится и главным, и вычислительным, и диспетчером ввода-вывода.
 */
public class FakeDispatcherProvider(dispatcher: CoroutineDispatcher) : DispatcherProvider {
    /** Главный поток — диспетчер теста. */
    override val main: CoroutineDispatcher = dispatcher

    /** Вычисления — диспетчер теста. */
    override val default: CoroutineDispatcher = dispatcher

    /** Ввод-вывод — диспетчер теста. */
    override val io: CoroutineDispatcher = dispatcher
}
