/*
 * PhotosPackage.kt
 * Inly Android · Services · Устройства
 *
 * Что делает: открытый текст снимка фото из телефонной книги (C-0043, ADR-057,
 * protocol/history-package.md § «Снимок фото»): кадры `photos` + `photo` (id контакта, байты миниатюры);
 * отпечаток снимка — чтобы телефон не слал одно и то же.
 * Зачем: на десктопе у контакта без своего фото в Inly — то же фото из книги, что на телефоне;
 * сервер видит только шифротекст.
 * Связи: HistoryTransferService.sendPhotos / receivePhotos (шифр и загрузка); аналог на iOS — PhotosPackage.swift.
 */

package chat.inly.messenger.services.devices

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** Миллисекунд в секунде. */
private const val MILLIS_PER_SECOND = 1000

/** Снимок фото из книги: поток кадров `u32 длина ‖ заголовок JSON ‖ тело`. */
public object PhotosPackage {
    /** Предел одной миниатюры, байт (больше — не шлётся). */
    public const val PHOTO_LIMIT: Int = 512 * 1024

    /** Предел снимка, байт. */
    public const val TOTAL_LIMIT: Long = 20L * 1024 * 1024

    private val json = Json { ignoreUnknownKeys = true }

    /** Что войдёт в снимок: без пустых и слишком больших, по id, до [TOTAL_LIMIT]. */
    public fun select(photos: Map<String, ByteArray>): Map<String, ByteArray> {
        var total = 0L
        val result = linkedMapOf<String, ByteArray>()
        for ((id, bytes) in photos.toSortedMap()) {
            if (bytes.isEmpty() || bytes.size > PHOTO_LIMIT || total + bytes.size > TOTAL_LIMIT) continue
            total += bytes.size
            result[id.lowercase()] = bytes
        }
        return result
    }

    /** Отпечаток снимка: SHA-256 по отсортированным `id ‖ байты` (base64url без `=`). */
    public fun digest(photos: Map<String, ByteArray>): String {
        val sha = MessageDigest.getInstance("SHA-256")
        for ((id, bytes) in select(photos)) {
            sha.update(id.toByteArray(Charsets.UTF_8))
            sha.update(0)
            sha.update(bytes)
        }
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(sha.digest())
    }

    /** Пишет снимок [photos] (через [select]) в [file]. */
    internal fun write(
        file: File,
        photos: Map<String, ByteArray>,
        now: Long = System.currentTimeMillis() / MILLIS_PER_SECOND
    ) {
        DataOutputStream(file.outputStream().buffered()).use { out ->
            out.frame("""{"type":"photos","version":1,"created_at":$now}""", ByteArray(0))
            for ((id, bytes) in select(photos)) {
                out.frame("""{"type":"photo","contact_id":"$id","size":${bytes.size}}""", bytes)
            }
        }
    }

    /** Читает снимок: id контакта → байты; не снимок фото — null. */
    internal fun read(input: InputStream): Map<String, ByteArray>? {
        // Кадры снимка; null — поток пуст или пакет испорчен.
        val frames = readFrames(DataInputStream(input.buffered())) ?: return null
        if (frames.first().type != "photos") return null
        val result = linkedMapOf<String, ByteArray>()
        for (frame in frames) {
            // id контакта в кадре миниатюры.
            val id = frame.id
            if (frame.type == "photo" && id != null && frame.body.isNotEmpty()) result[id] = frame.body
        }
        return result
    }

    /** Все кадры снимка; null — поток пуст или пакет испорчен. */
    private fun readFrames(data: DataInputStream): List<PhotoFrame>? {
        // Прочитанные кадры.
        val frames = mutableListOf<PhotoFrame>()
        while (true) {
            // Итог разбора очередного кадра.
            val read = readFrame(data, first = frames.isEmpty())
            if (read == FrameRead.Broken) return null
            if (read !is FrameRead.Next) return frames.ifEmpty { null }
            frames += read.frame
        }
    }

    /** Один кадр снимка: кадр, конец потока или испорченный пакет. */
    private fun readFrame(data: DataInputStream, first: Boolean): FrameRead {
        val length = try {
            data.readInt()
        } catch (_: EOFException) {
            return FrameRead.End
        }
        // Разобранный кадр; null — пакет испорчен.
        val frame = frameOrNull(data, length, first)
        return if (frame == null) FrameRead.Broken else FrameRead.Next(frame)
    }

    /** Кадр заголовка длиной [length]; `null` — пакет испорчен. */
    private fun frameOrNull(data: DataInputStream, length: Int, first: Boolean): PhotoFrame? {
        if (length !in 1..MAX_HEADER) return null
        val header = ByteArray(length).also(data::readFully).toString(Charsets.UTF_8)
        val obj = runCatching { json.parseToJsonElement(header) as? JsonObject }.getOrNull() ?: return null
        return frameOf(data, obj, first)
    }

    /** Кадр из разобранного заголовка [obj]; `null` — не снимок фото или негодный размер. */
    private fun frameOf(data: DataInputStream, obj: JsonObject, first: Boolean): PhotoFrame? {
        val type = (obj["type"] as? JsonPrimitive)?.contentOrNull
        if (first && type != "photos") return null
        val size = (obj["size"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
        if (size !in 0..PHOTO_LIMIT) return null
        val body = ByteArray(size).also(data::readFully)
        val id = (obj["contact_id"] as? JsonPrimitive)?.contentOrNull?.lowercase()
        return PhotoFrame(type, id, body)
    }

    /**
     * Кадр снимка.
     *
     * @property type тип кадра (`photos` — заголовок, `photo` — миниатюра).
     * @property id id контакта (у `photo`).
     * @property body тело кадра.
     */
    private class PhotoFrame(val type: String?, val id: String?, val body: ByteArray)

    /** Что вернул разбор одного кадра. */
    private sealed interface FrameRead {
        /**
         * Кадр прочитан.
         *
         * @property frame сам кадр.
         */
        class Next(val frame: PhotoFrame) : FrameRead

        /** Поток кончился. */
        object End : FrameRead

        /** Пакет испорчен. */
        object Broken : FrameRead
    }

    private fun DataOutputStream.frame(header: String, body: ByteArray) {
        val bytes = header.toByteArray(Charsets.UTF_8)
        writeInt(bytes.size)
        write(bytes)
        write(body)
    }

    private const val MAX_HEADER = 64 * 1024
}
