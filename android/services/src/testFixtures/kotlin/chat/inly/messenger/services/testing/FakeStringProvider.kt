/*
 * FakeStringProvider.kt
 * Inly Android · Services · Тестовые фейки
 *
 * Что делает: отдаёт вместо строки ресурса её номер и аргументы: `s<номер>[арг1|арг2]`; язык — английский.
 * Зачем: тесты инструментов проверяют, какая строка выбрана и что в неё подставлено, без ресурсов Android.
 * Связи: реализует StringProvider; читают тесты инструментов и движка.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.text.StringProvider
import java.util.Locale

/**
 * Строки номерами.
 *
 * @property locale язык интерфейса теста.
 */
public class FakeStringProvider(override val locale: Locale = Locale.ENGLISH) : StringProvider {
    /** `s<номер>[аргументы через |]`. */
    override fun get(id: Int, vararg args: Any): String = text(id, *args)

    /** Формат строки фейка. */
    public companion object {
        /** Ожидаемый текст строки [id] с аргументами [args]. */
        public fun text(id: Int, vararg args: Any): String = "s$id" + args.joinToString("|", "[", "]")
    }
}
