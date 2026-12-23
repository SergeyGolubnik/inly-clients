/*
 * LiveJournal.kt
 * Inly Android · Services · Геопозиция
 *
 * Что делает: журнал трансляций этого телефона на диске: чат, сообщение, срок и состав группы.
 * Координат нет.
 * Зачем: после перезапуска трансляция продолжается, а остановка без сети досылается (C-0118, ADR-105).
 * Связи: ведёт LiveLocationController; файл — в папке приложения, вне резервных копий.
 */

package chat.inly.messenger.services.location

import chat.inly.messenger.core.logging.AppLog
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/**
 * Трансляция, начатая на этом телефоне.
 *
 * @property clientId ключ идемпотентности сообщения: по нему находится строка истории.
 * @property contactId чат.
 * @property text запасной текст без координат.
 * @property seconds срок, секунды.
 * @property until когда кончится, секунды Unix.
 * @property messageId id на сервере; `null` — начало ещё не принято.
 * @property members состав группы при начале; `null` — личный чат или начало не принято.
 * @property stopped остановлена, собеседникам осталось сообщить о конце.
 */
@Serializable
public data class LiveShare(
    val clientId: String,
    val contactId: String,
    val text: String,
    val seconds: Int,
    val until: Long,
    val messageId: String? = null,
    val members: Set<String>? = null,
    val stopped: Boolean = false,
)

/** Журнал трансляций. */
internal interface LiveJournal {
    /** Записанные трансляции. */
    fun read(): List<LiveShare>

    /** Заменить записанное. */
    fun write(shares: List<LiveShare>)
}

/** Журнал в файле [file]. */
internal class FileLiveJournal(private val file: File) : LiveJournal {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(LiveShare.serializer())

    override fun read(): List<LiveShare> =
        runCatching { file.takeIf(File::exists)?.readText()?.let { json.decodeFromString(serializer, it) } }
            .getOrNull().orEmpty()

    override fun write(shares: List<LiveShare>) {
        try {
            if (shares.isEmpty()) {
                file.delete()
                return
            }
            val fresh = File(file.parentFile, "${file.name}.tmp")
            fresh.writeText(json.encodeToString(serializer, shares))
            fresh.renameTo(file)
        } catch (failure: IOException) {
            AppLog.note("геопозиция: журнал не записан (${failure.javaClass.simpleName})")
        }
    }
}
