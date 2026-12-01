// Одна установка десктопа на Mac (C-0062, ADR-065): сайт и Mac App Store — одно приложение `chat.inly.messenger` в песочнице.
// Здесь: перенос данных старой версии с сайта (`chat.inly.desktop`, без песочницы), один запущенный экземпляр и поиск
// других копий Inly на диске.
package chat.inly.messenger.services.desktop

import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import java.util.concurrent.TimeUnit

/** Установка десктопа: переезд данных, единственный экземпляр, другие копии. */
public object DesktopInstall {
    /** Bundle ID нынешней сборки и старой сборки с сайта. */
    private val BUNDLE_IDS = listOf("chat.inly.messenger", "chat.inly.desktop")

    /** Признак, что папка данных уже обжита: настройки устройства. */
    private const val SETTINGS_FILE = "settings.preferences_pb"

    /** Блокировка единственного экземпляра; держится до выхода процесса. */
    private var lock: FileLock? = null

    /** Настоящая домашняя папка: в песочнице `user.home` — контейнер `~/Library/Containers/<id>/Data`. */
    internal fun realHome(home: String = System.getProperty("user.home")): String =
        home.substringBefore("/Library/Containers/")

    /**
     * Первый запуск в песочнице: данные старой версии с сайта (`~/Library/Application Support/Inly`) копируются
     * в контейнер — привязка и история сохраняются. Нужен доступ на чтение (временное исключение в entitlements сайта);
     * без него (сборка Mac App Store) — тихо ничего, компьютер привязывается заново.
     */
    public fun migrateLegacy(root: File = DesktopPaths.root, home: String = System.getProperty("user.home")): Boolean {
        if (!home.contains("/Library/Containers/") || File(root, SETTINGS_FILE).exists()) return false
        val legacy = File(realHome(home), "Library/Application Support/Inly")
        if (!File(legacy, SETTINGS_FILE).canRead()) return false
        return runCatching { legacy.copyRecursively(root, overwrite = false) }.getOrDefault(false)
    }

    /** Занять единственный экземпляр; `false` — Inly уже запущен (второй процесс должен выйти). */
    public fun acquireSingleInstance(root: File = DesktopPaths.root): Boolean = runCatching {
        val channel = RandomAccessFile(File(root, ".instance.lock"), "rw").channel
        channel.tryLock()?.also { lock = it } != null
    }.getOrDefault(true)

    /** Другие копии Inly (.app) на этом Mac, кроме запущенной; пусто — не Mac или Spotlight недоступен. */
    public fun otherCopies(self: String? = System.getProperty("jpackage.app-path")): List<String> {
        if (!System.getProperty("os.name").lowercase().contains("mac")) return emptyList()
        val own = self?.substringBefore(".app/")?.plus(".app")
        val query = BUNDLE_IDS.joinToString(" || ") { "kMDItemCFBundleIdentifier == '$it'" }
        val found = runCatching {
            val process = ProcessBuilder("/usr/bin/mdfind", query).redirectErrorStream(true).start()
            val lines = process.inputStream.bufferedReader().readLines()
            process.waitFor(MDFIND_SECONDS, TimeUnit.SECONDS)
            lines
        }.getOrDefault(emptyList())
        // В песочнице Spotlight видит не всё — плюс типичные места установки.
        val home = realHome()
        val usual = listOf("/Applications", "$home/Applications", "$home/Downloads", "$home/Desktop")
            .map { dir -> "$dir/Inly.app" }
        // У десктопа есть Contents/MacOS; у iOS-сборок Xcode с тем же bundle ID — нет.
        return (found + usual).distinct()
            .filter { path -> isDesktopCopy(path) && path != own && File(path, "Contents/MacOS").isDirectory }
    }

    /** Копия десктопа, а не iOS-сборка Xcode или папка сборки. */
    internal fun isDesktopCopy(path: String): Boolean =
        path.endsWith(".app") && "/DerivedData/" !in path && "/build/" !in path && "/Wrapper/" !in path

    private const val MDFIND_SECONDS = 5L
}
