/*
 * DriveBackupStorage.kt
 * Inly Android · Services · Копия переписки
 *
 * Что делает: копия переписки в скрытой папке приложения на Google Drive (`appDataFolder`, C-0065, ADR-070
 * § «Пересмотр»): список, скачивание, загрузка (resumable, файл заменяется целиком), удаление — REST Drive v3 с токеном
 * доступа scope `drive.appdata`. Пути копии (`<device_id>.inlybak`, `inly-media/<имя>`) — имена файлов как есть.
 * Зачем: пользователь ничего не выбирает — копия лежит в его Google Drive, видна только Inly; Google содержимое
 * не читает (файлы зашифрованы до загрузки).
 * Связи: BackupStorage, AndroidBackup (токен из DriveAccess). Только OkHttp — проверяется тестом на JVM.
 */

package chat.inly.messenger.services.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * Скрытая папка приложения на Google Drive.
 *
 * @property client HTTP.
 * @property token токен доступа `drive.appdata`.
 * @property tempDir временные файлы загрузки.
 * @property base адрес API (тесты подменяют).
 */
public class DriveBackupStorage(
    private val client: OkHttpClient,
    private val token: String,
    private val tempDir: File,
    private val base: HttpUrl = API.toHttpUrl(),
) : BackupStorage {
    /** Сервер ответил 401: токен просрочен или доступ отозван. */
    @Volatile
    public var unauthorized: Boolean = false
        private set

    private var cache: Map<String, String>? = null

    override fun open(path: String): InputStream? {
        val id = ids()[path] ?: return null
        val response = call(fetch(files(id).newBuilder().addQueryParameter("alt", "media").build()))
        return if (response.isSuccessful) response.body.byteStream() else null.also { response.close() }
    }

    override fun write(path: String, body: (OutputStream) -> Unit): Boolean = runCatching {
        val temp = File.createTempFile("drive-", ".tmp", tempDir.also { it.mkdirs() })
        try {
            temp.outputStream().use(body)
            upload(path, temp)
        } finally {
            temp.delete()
        }
    }.getOrDefault(false)

    override fun mediaNames(): Set<String> =
        ids().keys.filter { it.startsWith(MEDIA_PREFIX) }.map { it.removePrefix(MEDIA_PREFIX) }.toSet()

    override fun backups(): List<String> =
        ids().keys.filter { '/' !in it && it.endsWith(BackupService.EXTENSION) }

    override fun delete(path: String) {
        val id = ids()[path] ?: return
        runCatching { call(request(files(id)).delete().build()).close() }
        cache = cache?.minus(path)
    }

    /** Загрузка resumable: сессия (новый файл в `appDataFolder` или замена прежнего), затем файл одним PUT. */
    private fun upload(path: String, file: File): Boolean {
        val id = session(path)?.let { location ->
            call(request(location.toHttpUrl()).put(file.asRequestBody(BINARY)).build()).use { response ->
                response.takeIf { it.isSuccessful }
                    ?.let { Json.parseToJsonElement(it.body.string()).jsonObject["id"]?.jsonPrimitive?.content }
            }
        }
        if (id != null) cache = ids() + (path to id)
        return id != null
    }

    /** Адрес сессии загрузки или `null`. */
    private fun session(path: String): String? {
        val existing = ids()[path]
        val session = if (existing == null) {
            val meta = """{"name":${Json.encodeToString(path)},"parents":["appDataFolder"]}"""
            request(uploads(null)).post(meta.toRequestBody(JSON))
        } else {
            request(uploads(existing)).patch("{}".toRequestBody(JSON))
        }
        return call(session.build()).use { if (it.isSuccessful) it.header("Location") else null }
    }

    /** Имя → id всех файлов папки приложения (постранично; один раз на экземпляр, дальше — по записям). */
    private fun ids(): Map<String, String> = cache ?: buildMap {
        var page: String? = null
        do {
            val url = files(null).newBuilder()
                .addQueryParameter("spaces", "appDataFolder")
                .addQueryParameter("fields", "nextPageToken,files(id,name)")
                .addQueryParameter("pageSize", PAGE_SIZE)
                .apply { page?.let { addQueryParameter("pageToken", it) } }
                .build()
            val json = call(fetch(url)).use { response ->
                check(response.isSuccessful) { "drive list ${response.code}" }
                Json.parseToJsonElement(response.body.string()).jsonObject
            }
            json["files"]?.jsonArray?.forEach { item -> putFile(item.jsonObject) }
            page = json["nextPageToken"]?.jsonPrimitive?.content
        } while (page != null)
    }.also { cache = it }

    private fun MutableMap<String, String>.putFile(item: JsonObject) {
        val name = item["name"]?.jsonPrimitive?.content ?: return
        val id = item["id"]?.jsonPrimitive?.content ?: return
        putIfAbsent(name, id)
    }

    private fun files(id: String?): HttpUrl =
        base.newBuilder().addPathSegments("drive/v3/files").apply { id?.let(::addPathSegment) }.build()

    private fun uploads(id: String?): HttpUrl = base.newBuilder().addPathSegments("upload/drive/v3/files")
        .apply { id?.let(::addPathSegment) }
        .addQueryParameter("uploadType", "resumable")
        .build()

    private fun request(url: HttpUrl): Request.Builder =
        Request.Builder().url(url).header("Authorization", "Bearer $token")

    private fun fetch(url: HttpUrl): Request = request(url).get().build()

    private fun call(request: Request): Response = client.newCall(request).execute().also {
        if (it.code == UNAUTHORIZED) unauthorized = true
    }

    private companion object {
        const val API = "https://www.googleapis.com/"
        const val MEDIA_PREFIX = "${BackupMedia.DIR}/"
        const val PAGE_SIZE = "1000"
        const val UNAUTHORIZED = 401
        val JSON = "application/json; charset=UTF-8".toMediaType()
        val BINARY = "application/octet-stream".toMediaType()
    }
}
