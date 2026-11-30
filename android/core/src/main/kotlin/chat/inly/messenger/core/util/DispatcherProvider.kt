/*
 * DispatcherProvider.kt
 * Inly Android · Core · Утилиты
 *
 * Что делает: описывает набор диспетчеров корутин.
 * Зачем: диспетчеры передаются через конструктор, чтобы тесты шли на тестовом диспетчере (.tech/kotlin.md).
 * Связи: реализация — DefaultDispatcherProvider; в тестах — FakeDispatcherProvider из testFixtures :services.
 */

package chat.inly.messenger.core.util

import kotlinx.coroutines.CoroutineDispatcher

/** Диспетчеры корутин приложения. */
public interface DispatcherProvider {
    /** Главный поток: состояние экранов. */
    public val main: CoroutineDispatcher

    /** Вычисления: разбор событий, подсчёты. */
    public val default: CoroutineDispatcher

    /** Блокирующий ввод-вывод: сеть, диск, звуковые устройства. */
    public val io: CoroutineDispatcher
}
