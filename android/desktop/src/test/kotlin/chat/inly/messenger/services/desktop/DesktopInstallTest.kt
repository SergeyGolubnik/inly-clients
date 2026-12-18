package chat.inly.messenger.services.desktop

import java.io.File
import java.nio.file.Files
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/** Установка десктопа (C-0062): домашняя папка в песочнице, перенос старых данных, фильтр копий. */
class DesktopInstallTest {
    @Test
    fun realHomeStripsContainer() {
        assertEquals("/Users/a", DesktopInstall.realHome("/Users/a/Library/Containers/chat.inly.messenger/Data"))
        assertEquals("/Users/a", DesktopInstall.realHome("/Users/a"))
    }

    @Test
    fun migratesLegacyDataOnceIntoEmptyContainer() {
        val home = Files.createTempDirectory("home").toFile()
        val legacy = File(home, "Library/Application Support/Inly").apply { mkdirs() }
        File(legacy, "settings.preferences_pb").writeText("old")
        File(legacy, "attachments").mkdirs()
        val container = File(home, "Library/Containers/chat.inly.messenger/Data")
        val root = File(container, "Library/Application Support/Inly").apply { mkdirs() }
        // Моделируем путь песочницы macOS и на Windows.
        val sandboxHome = container.invariantSeparatorsPath
        assertTrue(DesktopInstall.migrateLegacy(root, sandboxHome))
        assertEquals("old", File(root, "settings.preferences_pb").readText())
        // Второй запуск: данные уже есть — ничего не переносится.
        assertFalse(DesktopInstall.migrateLegacy(root, sandboxHome))
    }

    @Test
    fun noMigrationOutsideSandbox() {
        val root = Files.createTempDirectory("root").toFile()
        assertFalse(DesktopInstall.migrateLegacy(root, "/Users/a"))
    }

    @Test
    fun filtersBuildCopies() {
        assertTrue(DesktopInstall.isDesktopCopy("/Applications/Inly.app"))
        assertFalse(DesktopInstall.isDesktopCopy("/x/DerivedData/Build/Inly.app"))
        assertFalse(DesktopInstall.isDesktopCopy("/x/desktop/build/compose/binaries/main/app/Inly.app"))
    }
}
