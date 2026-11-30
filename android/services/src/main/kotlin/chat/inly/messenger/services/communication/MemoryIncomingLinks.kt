/*
 * MemoryIncomingLinks.kt
 * Inly Android · Services · Общение
 *
 * Что делает: хранит код входящей ссылки приглашения в памяти процесса.
 * Зачем: код нужен только между интентом и показом экрана ссылки; на диск он не пишется.
 * Связи: реализует IncomingLinks; создаёт ServicesGraph.
 */

package chat.inly.messenger.services.communication

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Код входящей ссылки в памяти. */
internal class MemoryIncomingLinks : IncomingLinks {
    /** Код ссылки. */
    private val _code = MutableStateFlow<String?>(null)

    /** Код ссылки только для чтения. */
    override val code: StateFlow<String?> = _code.asStateFlow()

    /** Запоминает код. */
    override fun receive(code: String) {
        _code.value = code
    }

    /** Гасит просьбу. */
    override fun handled() {
        _code.value = null
    }
}
