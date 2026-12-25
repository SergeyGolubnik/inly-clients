/*
 * BackupFile.kt
 * Inly Android · Services · Копия переписки
 *
 * Что делает: файл копии `<device_id>.inlybak` (C-0065, ADR-070, protocol/history-transfer.md § «Файл копии»):
 * `"INLYBAK1" ‖ u32 BE длина заголовка ‖ заголовок JSON ‖ части`. Записать из открытого текста (поток кадров пакета
 * истории), прочитать обратно, перезаписать обёртку ключа при смене фразы без перешифровки тела.
 * Зачем: один формат на Android и iOS — копия переезжает между платформами через общее облако.
 * Связи: BackupCrypto; открытый текст — HistoryPackage; тест — BackupFileTest. Аналог на iOS — BackupFile.swift.
 */

package chat.inly.messenger.services.backup

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream

/**
 * Обёртка MBK в заголовке.
 *
 * @property type чем обёрнут (сейчас только `phrase`).
 * @property iv iv AES-GCM, base64url.
 * @property ct MBK под ключом, base64url.
 */
@Serializable
public data class BackupWrap(val type: String, val iv: String, val ct: String)

/**
 * Заголовок копии.
 *
 * @property version версия формата (1).
 * @property createdAt время копии, unix-с.
 * @property deviceId id телефона учётной записи.
 * @property wraps обёртки MBK.
 * @property dataKey ключ данных под MBK.
 * @property parts частей тела.
 */
@Serializable
public data class BackupHeader(
    val version: Int = 1,
    @SerialName("created_at") val createdAt: Long,
    @SerialName("device_id") val deviceId: String,
    val wraps: List<BackupWrap>,
    @SerialName("data_key") val dataKey: WrappedKey,
    val parts: Int,
)

/**
 * Чья и какая копия пишется.
 *
 * @property deviceId id телефона учётной записи.
 * @property createdAt время копии, unix-с.
 * @property wraps обёртки MBK (обычно одна — ключом фразы).
 */
public data class BackupMeta(val deviceId: String, val createdAt: Long, val wraps: List<BackupWrap>)

/** Итог чтения копии. */
public sealed interface BackupReadResult {
    /** Открыта, открытый текст записан; [header] — заголовок, [mbk] — ключ копии. */
    public class Opened(public val header: BackupHeader, public val mbk: ByteArray) : BackupReadResult

    /** Не файл копии или неизвестная версия. */
    public data object NotBackup : BackupReadResult

    /** Ключ фразы не подошёл. */
    public data object WrongKey : BackupReadResult

    /** Файл обрезан, части переставлены или испорчены. */
    public data object Corrupt : BackupReadResult
}

/** Формат файла копии. */
internal object BackupFile {
    /** Кусок открытого текста в части, байт (как в пакете истории). */
    const val CHUNK = 524_288

    /** Тип обёртки ключом фразы. */
    const val WRAP_PHRASE = "phrase"

    /** Обёртка ключом автоматического возврата (C-0125, ADR-114). */
    const val WRAP_AUTO = "auto"

    private val MAGIC = "INLYBAK1".toByteArray()
    private const val MAX_HEADER = 64 * 1024
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Пишет копию в [out]: открытый текст [plain] длиной [plainSize] байт шифруется новым DK, DK — под [mbk],
     * чья копия и обёртки MBK — [meta].
     */
    fun write(out: OutputStream, plain: InputStream, plainSize: Long, mbk: ByteArray, meta: BackupMeta) {
        val parts = maxOf(1L, (plainSize + CHUNK - 1) / CHUNK).toInt()
        val dk = BackupCrypto.newKey()
        val header = BackupHeader(
            createdAt = meta.createdAt,
            deviceId = meta.deviceId,
            wraps = meta.wraps,
            dataKey = BackupCrypto.wrapDataKey(mbk, dk, meta.deviceId, meta.createdAt),
            parts = parts,
        )
        val data = DataOutputStream(out)
        writeHeader(data, header)
        for (index in 0 until parts) {
            val chunk = plain.readUpTo(CHUNK)
            data.write(BackupCrypto.sealPart(dk, index, index == parts - 1, chunk))
        }
        data.flush()
    }

    /**
     * Читает копию из [input] в [plain]; MBK открывается [unwrap] по обёрткам заголовка. Обрезанный файл, лишние
     * байты, неверный номер части — [BackupReadResult.Corrupt]: молча неполная копия не импортируется.
     */
    fun read(input: InputStream, plain: OutputStream, unwrap: (List<BackupWrap>) -> ByteArray?): BackupReadResult {
        val data = DataInputStream(input)
        val header = readHeader(data)
        val mbk = header?.let { unwrap(it.wraps) }
        val dk = if (header != null && mbk != null) {
            BackupCrypto.unwrapDataKey(mbk, header.dataKey, header.deviceId, header.createdAt)
        } else {
            null
        }
        return when {
            header == null -> BackupReadResult.NotBackup
            mbk == null -> BackupReadResult.WrongKey
            dk == null || !readBody(data, plain, dk, header.parts) -> BackupReadResult.Corrupt
            else -> BackupReadResult.Opened(header, mbk)
        }
    }

    /** Части по порядку в [plain]; false — обрезано, лишние байты, не тот номер или признак последней. */
    private fun readBody(data: DataInputStream, plain: OutputStream, dk: ByteArray, parts: Int): Boolean {
        // Полная часть и наименьшая допустимая.
        val full = CHUNK + BackupCrypto.IV_BYTES + BackupCrypto.TAG_BYTES
        val least = BackupCrypto.IV_BYTES + BackupCrypto.TAG_BYTES
        var index = 0
        var intact = true
        while (intact && index < parts) {
            val last = index == parts - 1
            val part = if (last) data.readBytes() else data.readUpTo(full)
            val opened = if (part.size in least..full && (last || part.size == full)) {
                BackupCrypto.openPart(dk, index, last, part)
            } else {
                null
            }
            if (opened != null) plain.write(opened)
            intact = opened != null
            index += 1
        }
        plain.flush()
        return intact
    }

    /** Только заголовок (дата копии для экрана), без ключей; `null` — не копия. */
    fun header(input: InputStream): BackupHeader? = readHeader(DataInputStream(input))

    /** Копия с новыми обёртками [wraps] (смена фразы): тело копируется как есть, DK и MBK те же. */
    fun rewrap(input: InputStream, out: OutputStream, wraps: List<BackupWrap>): Boolean {
        val data = DataInputStream(input)
        val header = readHeader(data) ?: return false
        val target = DataOutputStream(out)
        writeHeader(target, header.copy(wraps = wraps))
        data.copyTo(target)
        target.flush()
        return true
    }

    private fun writeHeader(out: DataOutputStream, header: BackupHeader) {
        val bytes = json.encodeToString(BackupHeader.serializer(), header).toByteArray(Charsets.UTF_8)
        out.write(MAGIC)
        out.writeInt(bytes.size)
        out.write(bytes)
    }

    private fun readHeader(data: DataInputStream): BackupHeader? = runCatching {
        val magic = ByteArray(MAGIC.size).also(data::readFully)
        if (!magic.contentEquals(MAGIC)) return null
        val length = data.readInt()
        if (length <= 0 || length > MAX_HEADER) return null
        val bytes = ByteArray(length).also(data::readFully)
        json.decodeFromString(BackupHeader.serializer(), String(bytes, Charsets.UTF_8))
            .takeIf { it.version == 1 && it.parts > 0 }
    }.getOrElse { if (it is EOFException || it is IllegalArgumentException) null else throw it }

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
