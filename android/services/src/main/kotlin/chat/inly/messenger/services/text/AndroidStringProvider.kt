/*
 * AndroidStringProvider.kt
 * Inly Android · Services · Тексты
 *
 * Что делает: берёт строки и язык интерфейса из ресурсов приложения.
 * Зачем: язык приложения на Android 13+ выбирается в системных настройках, и ресурсы `Context` приложения
 * уже идут за ним — отдельный выбор языка здесь не нужен.
 * Связи: создаёт ServicesGraph; реализует StringProvider.
 */

package chat.inly.messenger.services.text

import android.content.Context
import java.util.Locale

/**
 * Строки из ресурсов приложения.
 *
 * @property context контекст приложения.
 */
internal class AndroidStringProvider(private val context: Context) : StringProvider {
    /** Первый язык конфигурации ресурсов — язык интерфейса. */
    override val locale: Locale
        get() = context.resources.configuration.locales[0]

    /** Строка ресурса с аргументами. */
    override fun get(id: Int, vararg args: Any): String = context.getString(id, *args)
}
