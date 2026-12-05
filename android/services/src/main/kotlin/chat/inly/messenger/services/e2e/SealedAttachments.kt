/*
 * SealedAttachments.kt
 * Inly Android · Services · Сквозное шифрование · Вложения
 *
 * Что делает: шифрует файл вложения до загрузки — AES-256-GCM случайным ключом, по частям [CHUNK] байт, nonce = номер
 * части; ключ, тип, имя и настоящий размер уходят внутри зашифрованного сообщения (E2eContent.attachment). При
 * скачивании — расшифровывает обратно (protocol/e2e.md § Содержимое).
 * Зачем: сервер хранит только шифротекст; тип и имя файла ему не видны.
 * Связи: оборачивает HttpAttachmentsBackend; ключи — AttachmentKeys (SecureStore); решение «шифровать ли» — E2eEngine.
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.e2e.E2eStore.Companion.b64
import chat.inly.messenger.services.e2e.E2eStore.Companion.unb64
import chat.inly.messenger.services.messages.AttachmentSlot
import chat.inly.messenger.services.messages.AttachmentUpload
import chat.inly.messenger.services.messages.AttachmentsBackend
import chat.inly.messenger.services.storage.SecureStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Ключ шифрованного вложения (часть содержимого конверта).
 *
 * @property id id вложения на сервере.
 * @property key ключ AES-256, base64.
 * @property mime настоящий тип файла.
 * @property name имя документа.
 * @property size размер файла до шифрования, байт.
 * @property chunk размер части до шифрования, байт.
 */
@Serializable
internal data class AttachmentKey(
    val id: String,
    val key: String,
    val mime: String,
    val name: String? = null,
    val size: Long,
    val chunk: Int,
)

/** Ключи вложений этого устройства: свои — до отправки сообщения, чужие — для скачивания. */
internal class AttachmentKeys(private val secure: SecureStore) {
    /** Ключ вложения [id] или `null` — вложение открытое. */
    fun get(id: String): AttachmentKey? =
        secure.get("$PREFIX$id")?.let { text ->
            runCatching { JSON.decodeFromString(AttachmentKey.serializer(), text) }.getOrNull()
        }

    /** Запоминает ключ. */
    fun put(key: AttachmentKey) {
        secure.set("$PREFIX${key.id}", JSON.encodeToString(AttachmentKey.serializer(), key))
    }

    /** Значения. */
    private companion object {
        const val PREFIX = "e2e.att."
        val JSON = Json { ignoreUnknownKeys = true }
    }
}

/**
 * Сервер вложений с шифрованием.
 *
 * @property inner сервер без шифрования.
 * @property engine решает, шифровать ли для собеседника (у него есть ключи).
 * @property keys ключи вложений.
 */
internal class SealedAttachmentsBackend(
    private val inner: AttachmentsBackend,
    private val engine: E2eEngine,
    private val keys: AttachmentKeys,
) : AttachmentsBackend by inner {

    override suspend fun create(upload: AttachmentUpload): BackendResult<AttachmentSlot> {
        // Группа (C-0051) — всегда шифрованное (связки участников берёт отправка);
        // личный чат — если у собеседника есть ключи.
        val seal = if (GroupChat.isGroup(upload.contactId)) engine.ready() else engine.canSeal(upload.contactId)
        if (!seal) return inner.create(upload)
        val plain = upload.attachment
        val parts = ((plain.size + CHUNK - 1) / CHUNK).coerceAtLeast(1)
        val sealed = plain.copy(mime = OCTET, name = null, size = plain.size + parts * TAG_BYTES)
        val reply = inner.create(upload.copy(attachment = sealed, encrypted = true))
        if (reply !is BackendResult.Success) return reply
        val key = ByteArray(KEY_BYTES).also(RANDOM::nextBytes)
        keys.put(AttachmentKey(reply.value.id, b64(key), plain.mime, plain.name, plain.size, CHUNK))
        return BackendResult.Success(reply.value.copy(partBytes = CHUNK))
    }

    override suspend fun uploadPart(id: String, index: Int, bytes: ByteArray): BackendResult<Boolean> {
        val key = keys.get(id) ?: return inner.uploadPart(id, index, bytes)
        return inner.uploadPart(id, index, seal(unb64(key.key), index, bytes))
    }

    override suspend fun download(id: String): BackendResult<ByteArray> {
        val reply = inner.download(id)
        val key = keys.get(id)
        if (reply !is BackendResult.Success || key == null) return reply
        return open(reply.value, key)?.let { BackendResult.Success(it) } ?: run {
            AppLog.note("e2e: вложение не расшифровано")
            BackendResult.Failure(BackendError.Malformed)
        }
    }

    /** Расшифровка файла по частям `chunk + 16`; размер не сошёлся или часть испорчена — `null`. */
    private fun open(bytes: ByteArray, key: AttachmentKey): ByteArray? = try {
        val secret = unb64(key.key)
        val step = key.chunk + TAG_BYTES
        val out = java.io.ByteArrayOutputStream(key.size.toInt().coerceAtLeast(0))
        var index = 0
        var offset = 0
        while (offset < bytes.size) {
            val end = minOf(bytes.size, offset + step)
            out.write(crypt(Cipher.DECRYPT_MODE, secret, index, bytes.copyOfRange(offset, end)))
            offset = end
            index++
        }
        out.toByteArray().takeIf { it.size.toLong() == key.size }
    } catch (_: GeneralSecurityException) {
        null
    }

    /** Значения. */
    internal companion object {
        /** Часть до шифрования: с тегом (16 байт) она меньше предела части сервера (768 КБ). */
        const val CHUNK = 512 * 1024
        private const val TAG_BYTES = 16
        private const val KEY_BYTES = 32
        private const val NONCE_BYTES = 12
        private const val TAG_BITS = 128
        private const val OCTET = "application/octet-stream"
        private val RANDOM = SecureRandom()

        /** Шифрует часть [index] ключом [key]. */
        fun seal(key: ByteArray, index: Int, bytes: ByteArray): ByteArray =
            crypt(Cipher.ENCRYPT_MODE, key, index, bytes)

        /** AES-256-GCM, nonce — 8 нулевых байт и номер части (big-endian). */
        private fun crypt(mode: Int, key: ByteArray, index: Int, bytes: ByteArray): ByteArray {
            val nonce = ByteBuffer.allocate(NONCE_BYTES).putInt(NONCE_BYTES - Int.SIZE_BYTES, index).array()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            return cipher.doFinal(bytes)
        }
    }
}
