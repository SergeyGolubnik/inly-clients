// История сообщений десктопа (C-0027 Ф2): архив целиком в JSON-файле, запись атомарная.
// Android хранит в Room (ADR-045); переход десктопа на Room KMP/SQLite — когда история станет большой.
package chat.inly.messenger.services.desktop

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.messages.HistoryStorage
import chat.inly.messenger.services.messages.MessagesArchive
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.serialization.SerializationException

internal class JsonHistoryStorage(private val file: File) : HistoryStorage {
    override fun load(): MessagesArchive? =
        try {
            if (file.exists()) BackendJson.format.decodeFromString(MessagesArchive.serializer(), file.readText()) else null
        } catch (error: IOException) {
            AppLog.note("история: файл не прочитался (${error.javaClass.simpleName})"); null
        } catch (error: SerializationException) {
            AppLog.note("история: файл испорчен (${error.javaClass.simpleName})"); null
        }

    @Synchronized
    override fun save(archive: MessagesArchive) {
        file.parentFile.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(BackendJson.format.encodeToString(MessagesArchive.serializer(), archive))
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}
