/*
 * FakeIncomingLinks.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: держит код входящей ссылки приглашения в памяти.
 * Зачем: корень приложения проверяется без интентов: тест «открывает ссылку» вызовом `receive`.
 * Связи: реализует IncomingLinks; боевая реализация — MemoryIncomingLinks.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.communication.IncomingLinks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Код входящей ссылки в памяти. */
public class FakeIncomingLinks : IncomingLinks {
    /** Код, изменяемый тестом. */
    public val mutableCode: MutableStateFlow<String?> = MutableStateFlow(null)

    /** Код только для чтения. */
    override val code: StateFlow<String?> = mutableCode

    /** Приложение открыто по ссылке. */
    override fun receive(code: String) {
        mutableCode.value = code
    }

    /** Просьба погашена. */
    override fun handled() {
        mutableCode.value = null
    }
}
