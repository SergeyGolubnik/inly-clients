// Защищённое хранилище десктопа (C-0027 Ф2): файл в папке данных с правами только владельца.
// Системная связка ключей (Keychain/DPAPI) — улучшение после Ф7; пока как ssh-ключи: 0600 в домашней папке.
package chat.inly.messenger.services.desktop

import chat.inly.messenger.services.storage.SecureStore
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.Properties

/** Ключ-значение в `secure.properties`; запись атомарная (через временный файл). */
internal class FileSecureStore(private val file: File) : SecureStore {
    private val props = Properties().apply { if (file.exists()) file.inputStream().use(::load) }

    @Synchronized
    override fun get(key: String): String? = props.getProperty(key)

    @Synchronized
    override fun set(key: String, value: String?) {
        if (value == null) props.remove(key) else props.setProperty(key, value)
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.outputStream().use { props.store(it, null) }
        ownerOnly(tmp)
        Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
    }

    private fun ownerOnly(f: File) {
        try {
            Files.setPosixFilePermissions(f.toPath(), PosixFilePermissions.fromString("rw-------"))
        } catch (_: UnsupportedOperationException) {
            // Windows: файл в %APPDATA% пользователя, ACL профиля.
        }
    }
}
