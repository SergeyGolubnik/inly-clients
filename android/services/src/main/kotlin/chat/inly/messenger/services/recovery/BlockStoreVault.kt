/*
 * BlockStoreVault.kt
 * Inly Android · Services · Автоматический возврат
 *
 * Что делает: ключи автоматического возврата в Block Store. Копия уходит в резервное хранилище Google, только если
 * доступно сквозное шифрование (Android 9+ и блокировка экрана). Каждая учётная запись — отдельная запись.
 * Зачем: новый телефон с тем же аккаунтом Google получает ключ сам (C-0125, ADR-114).
 * Связи: AutoKeyVault, AutoRestore; protocol/recovery.md § «Автоматический возврат».
 */

package chat.inly.messenger.services.recovery

import android.content.Context
import chat.inly.messenger.core.logging.AppLog
import com.google.android.gms.auth.blockstore.Blockstore
import com.google.android.gms.auth.blockstore.DeleteBytesRequest
import com.google.android.gms.auth.blockstore.RetrieveBytesRequest
import com.google.android.gms.auth.blockstore.StoreBytesData
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Base64

/** Block Store как хранилище ключей. */
internal class BlockStoreVault(context: Context) : AutoKeyVault {
    private val client = Blockstore.getClient(context)

    override suspend fun available(): Boolean = guarded(false) { client.isEndToEndEncryptionAvailable.await() }

    override suspend fun list(): List<AutoKey>? = guarded(null) {
        client.retrieveBytes(RetrieveBytesRequest.Builder().setRetrieveAll(true).build()).await()
            .blockstoreDataMap
            .filterKeys { it.startsWith(PREFIX) }
            .values
            .mapNotNull { decode(it.bytes) }
            .sortedByDescending { it.savedAt }
    }

    override suspend fun save(key: AutoKey): Boolean = guarded(false) {
        val entry = Entry(encoder.encodeToString(key.entropy), key.name.take(NAME_MAX), key.savedAt)
        client.storeBytes(
            StoreBytesData.Builder()
                .setKey(PREFIX + key.id)
                .setBytes(json.encodeToString(Entry.serializer(), entry).toByteArray())
                .setShouldBackupToCloud(true)
                .build(),
        ).await()
        true
    }

    override suspend fun remove(id: String) {
        guarded(false) {
            client.deleteBytes(DeleteBytesRequest.Builder().setKeys(listOf(PREFIX + id)).build()).await()
        }
    }

    /** Нет Play services или хранилище отказало — [fallback] и строка в журнал. */
    private suspend fun <T> guarded(fallback: T, block: suspend () -> T): T = try {
        block()
    } catch (error: ApiException) {
        AppLog.note("авто-ключ: хранилище недоступно (${error.statusCode})")
        fallback
    }

    /** Запись хранилища; чужой или повреждённый формат — `null`. */
    private fun decode(bytes: ByteArray): AutoKey? = runCatching {
        val entry = json.decodeFromString(Entry.serializer(), bytes.decodeToString())
        Base64.getUrlDecoder().decode(entry.secret).takeIf { it.size == SECRET_BYTES }
            ?.let { AutoKey(it, entry.name, entry.savedAt) }
    }.getOrNull()

    /** Содержимое записи. */
    @Serializable
    private data class Entry(val secret: String, val name: String = "", val savedAt: Long = 0)

    private companion object {
        /** Начало имени записи; дальше `recovery_id`. */
        const val PREFIX = "chat.inly.auto."

        /** Имя не длиннее: запись Block Store ограничена 4 КБ. */
        const val NAME_MAX = 80

        /** Размер секрета. */
        const val SECRET_BYTES = 16

        val json = Json { ignoreUnknownKeys = true }
        val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
    }
}
