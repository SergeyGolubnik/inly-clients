/*
 * DesktopVersion.kt
 * Inly · Десктоп · Версия приложения
 *
 * Что делает: своя версия десктопа (jpackage кладёт её в `jpackage.app-version`, `:desktop:run` — в `inly.version`)
 * и сравнение «a новее b» по числам через точку.
 * Зачем: проверка обновления по полю `desktop` подписанного client-config (C-0027 Ф6), без своего сервера обновлений.
 * Связи: DesktopGraph.desktopUpdate; номер задаёт `packageVersion` в desktop/build.gradle.kts.
 */
package chat.inly.messenger.services.desktop

/** Новая версия и ссылка на файл для этой ОС. */
public data class DesktopUpdate(val version: String, val url: String)

/** Версия десктопа и сравнение версий. */
public object DesktopVersion {
    /** Своя версия или «dev» вне сборки. */
    public val current: String
        get() = System.getProperty("jpackage.app-version") ?: System.getProperty("inly.version") ?: "dev"

    /** true, если [candidate] новее [installed]; «dev» и мусор — никогда не обновляются. */
    public fun isNewer(candidate: String, installed: String): Boolean {
        val a = parts(candidate) ?: return false
        val b = parts(installed) ?: return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun parts(v: String): List<Int>? = v.split('.').map { it.toIntOrNull() ?: return null }
}
