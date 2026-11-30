/*
 * StringProvider.kt
 * Inly Android · Services · Тексты
 *
 * Что делает: отдаёт строки ресурсов и язык интерфейса тем, кто не может взять `Context`: инструментам модели,
 * поиску, демо-разговору.
 * Зачем: тексты для модели — на языке интерфейса, как и весь ответ (ADR-0010 iOS); в тестах строку подменяет фейк.
 * Связи: реализует AndroidStringProvider; читают AssistantToolbox, инструменты (`tools/`), демо-разговор.
 */

package chat.inly.messenger.services.text

import androidx.annotation.StringRes
import java.util.Locale

/** Строки ресурсов на языке интерфейса. */
public interface StringProvider {
    /** Язык интерфейса: даты и числа в текстах модели. */
    public val locale: Locale

    /** Строка [id] с позиционными аргументами [args]. */
    public fun get(@StringRes id: Int, vararg args: Any): String
}
