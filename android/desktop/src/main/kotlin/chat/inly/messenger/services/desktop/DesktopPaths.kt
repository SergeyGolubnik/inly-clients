// Папка данных десктопа (C-0027 Ф2): macOS ~/Library/Application Support/Inly, Windows %APPDATA%\Inly, иначе ~/.inly.
// Пакет services.desktop: десктопные реализации видят internal-классы общего кода (один модуль компиляции).
package chat.inly.messenger.services.desktop

import java.io.File

/** Где десктоп хранит настройки, ключ, историю и вложения. */
public object DesktopPaths {
    /** Корень данных; переопределяется `-Dinly.dataDir=` (тесты, второй экземпляр). */
    public val root: File by lazy {
        val override = System.getProperty("inly.dataDir")
        val os = System.getProperty("os.name").lowercase()
        val home = System.getProperty("user.home")
        val dir = when {
            override != null -> File(override)
            os.contains("mac") -> File(home, "Library/Application Support/Inly")
            os.contains("win") -> File(System.getenv("APPDATA") ?: home, "Inly")
            else -> File(home, ".inly")
        }
        dir.apply { mkdirs() }
    }
}
