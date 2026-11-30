/*
 * InterfaceLanguage.kt
 * Inly Android · Services · Общение
 *
 * Что делает: приводит локаль интерфейса к коду языка звонка: двухбуквенному (`ru`, `es`, `zh`) из списка языков
 * сервера, а старые коды Java (`iw`, `in`) — к современным (`he`, `id`); язык вне списка — английский.
 * Зачем: свой язык в приглашении сервер хранит как код языка (`language`, `peer_language`); Java отдаёт для иврита
 * `iw`, что сервер не знает; так же поступает iOS (`CallLanguageCatalog.code(forInterface:)`).
 * Связи: пользуется ServicesGraph (свой язык приглашения); проверяет InterfaceLanguageTest.
 */

package chat.inly.messenger.services.communication

import java.util.Locale

/** Код языка интерфейса. */
internal object InterfaceLanguage {
    /** Код языка звонка по локали [locale]; язык вне списка — `en`. */
    fun code(locale: Locale): String {
        // Язык без региона и письма; старые коды Java заменены современными.
        val language = when (val raw = locale.language) {
            "iw" -> "he"
            "in" -> "id"
            else -> raw
        }
        return if (language in CODES) language else "en"
    }

    /** Двухбуквенные коды языков, которые знает сервер (как `CallLanguageCatalog` на iOS). */
    private val CODES = setOf(
        "ru", "en", "uk", "fr", "de", "es", "it", "pt", "pl", "tr",
        "nl", "cs", "el", "sl", "hr", "sv", "ja", "zh", "ar", "he",
    )
}
