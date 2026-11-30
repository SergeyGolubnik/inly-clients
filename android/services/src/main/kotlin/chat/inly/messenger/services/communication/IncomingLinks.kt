/*
 * IncomingLinks.kt
 * Inly Android · Services · Общение
 *
 * Что делает: хранит код ссылки приглашения, с которой открыли приложение, пока экран ссылки его не покажет.
 * Зачем: ссылка приходит в интент (`https://inly.chat/c/<код>` или `inly://c/<код>`) раньше, чем готов экран;
 * корень приложения забирает код, показывает «Добавить в контакты?» и гасит просьбу.
 * Связи: реализует MemoryIncomingLinks (свой файл); пишет MainActivity, читает корень приложения (:app).
 */

package chat.inly.messenger.services.communication

import kotlinx.coroutines.flow.StateFlow

/** Код входящей ссылки. */
public interface IncomingLinks {
    /** Код, который ещё не показан экраном; `null` — ссылки нет. */
    public val code: StateFlow<String?>

    /** Приложение открыто по ссылке с кодом [code]. */
    public fun receive(code: String)

    /** Корень показал экран ссылки: просьба погашена. */
    public fun handled()
}
