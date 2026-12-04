/*
 * BackupStorage.kt
 * Inly Android · Services · Копия переписки
 *
 * Что делает: папка копии переписки, которую выбрал пользователь (C-0065, ADR-070): прочитать, записать целиком,
 * список вложений `inly-media/`, стереть. Пути — `<device_id>.inlybak` или `inly-media/<имя>`.
 * Зачем: сервис копии не знает, где папка (SAF на Android, файлы в тестах, папка на iOS).
 * Связи: BackupService; реализации — SafBackupStorage (Android), DirectoryBackupStorage (тесты, десктоп).
 */

package chat.inly.messenger.services.backup

import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** Папка копии. */
public interface BackupStorage {
    /** Файл [path]; нет — `null`. */
    public fun open(path: String): InputStream?

    /** Записать [path] целиком (прежний заменяется только после удачной записи); false — не удалось. */
    public fun write(path: String, body: (OutputStream) -> Unit): Boolean

    /** Имена файлов в `inly-media/`. */
    public fun mediaNames(): Set<String>

    /** Имена `*.inlybak` в корне папки. */
    public fun backups(): List<String>

    /** Стереть [path] (нет — ничего). */
    public fun delete(path: String)
}

/** Папка на диске: тесты и десктоп. */
public class DirectoryBackupStorage(private val root: File) : BackupStorage {
    override fun open(path: String): InputStream? = File(root, path).takeIf { it.isFile }?.inputStream()

    override fun write(path: String, body: (OutputStream) -> Unit): Boolean = runCatching {
        val target = File(root, path).also { it.parentFile?.mkdirs() }
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.outputStream().use(body)
        temp.renameTo(target) || error("переименование не удалось")
    }.getOrDefault(false)

    override fun mediaNames(): Set<String> =
        File(root, BackupMedia.DIR).listFiles()?.filter { it.isFile }?.map { it.name }?.toSet().orEmpty()

    override fun backups(): List<String> =
        root.listFiles()?.filter { it.isFile && it.name.endsWith(BackupService.EXTENSION) }?.map { it.name }.orEmpty()

    override fun delete(path: String) {
        File(root, path).delete()
    }
}
