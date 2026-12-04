/*
 * BackupMedia.kt
 * Inly Android · Services · Копия переписки
 *
 * Что делает: вложения копии переписки (C-0065, protocol/history-transfer.md § «Файл копии»): имя файла
 * `inly-media/<hex HMAC(MBK, "media\n<contact>\n<message>")[:16]>`, ключ файла и шифр частями с AAD, как тело копии.
 * Зачем: вложения догружаются только новые; имя не выдаёт id сообщения облаку.
 * Связи: BackupService, BackupCrypto; тест — BackupServiceTest.
 */

package chat.inly.messenger.services.backup

import java.io.InputStream
import java.io.OutputStream
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Вложения копии. */
internal object BackupMedia {
    /** Папка вложений в папке копии. */
    const val DIR = "inly-media"

    private const val NAME_BYTES = 16
    private const val HMAC = "HmacSHA256"

    /** Имя файла вложения. */
    fun name(mbk: ByteArray, contactId: String, messageId: String): String =
        hmac(mbk, "media\n$contactId\n$messageId").copyOf(NAME_BYTES).joinToString("") { "%02x".format(it) }

    /**
     * Ключ файла вложения: выводится из MBK (тот же файл — тот же ключ, повторно не грузится); в копию всё равно
     * пишется в кадре `file_ref`, читатель берёт его оттуда.
     */
    fun key(mbk: ByteArray, contactId: String, messageId: String): ByteArray =
        hmac(mbk, "media-key\n$contactId\n$messageId")

    /** Зашифровать [input] частями в [out]. */
    fun seal(input: InputStream, out: OutputStream, key: ByteArray) {
        var index = 0
        var chunk = input.readUpTo(BackupFile.CHUNK)
        do {
            val next = if (chunk.size == BackupFile.CHUNK) input.readUpTo(BackupFile.CHUNK) else ByteArray(0)
            val last = next.isEmpty()
            out.write(BackupCrypto.sealPart(key, index, last, chunk))
            chunk = next
            index += 1
        } while (!last)
        out.flush()
    }

    /** Расшифровать [input] в [out]; false — обрезано, переставлено или не тот ключ. */
    fun open(input: InputStream, out: OutputStream, key: ByteArray): Boolean {
        val full = BackupFile.CHUNK + BackupCrypto.IV_BYTES + BackupCrypto.TAG_BYTES
        var index = 0
        var part = input.readUpTo(full)
        var intact = part.isNotEmpty()
        var done = false
        while (intact && !done) {
            val next = if (part.size == full) input.readUpTo(full) else ByteArray(0)
            done = next.isEmpty()
            val plain = BackupCrypto.openPart(key, index, done, part)
            plain?.let(out::write)
            intact = plain != null
            part = next
            index += 1
        }
        out.flush()
        return intact
    }

    private fun hmac(key: ByteArray, text: String): ByteArray = Mac.getInstance(HMAC).run {
        init(SecretKeySpec(key, HMAC))
        doFinal(text.toByteArray())
    }

    /** До [limit] байт (меньше — только в конце потока). */
    private fun InputStream.readUpTo(limit: Int): ByteArray {
        val buffer = ByteArray(limit)
        var read = 0
        while (read < limit) {
            val n = read(buffer, read, limit - read)
            if (n < 0) break
            read += n
        }
        return if (read == limit) buffer else buffer.copyOf(read)
    }
}
