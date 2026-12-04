/*
 * DriveBackupStorageTest.kt
 * Inly Android · Services · Копия переписки · тесты
 *
 * Что проверяет: копия в `appDataFolder` Google Drive по REST v3 на фейковом Drive (перехватчик OkHttp): запись
 * нового файла и замена прежнего (тот же id), чтение, список копий и вложений постранично, удаление,
 * 401 → флаг `unauthorized`, токен в заголовке, файлы кладутся в `appDataFolder`.
 * Связи: DriveBackupStorage.
 */

package chat.inly.messenger.services.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Хранилище копии в Google Drive. */
class DriveBackupStorageTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val drive = FakeDrive()

    private fun storage(token: String = TOKEN) = DriveBackupStorage(
        client = OkHttpClient.Builder().addInterceptor(drive).build(),
        token = token,
        tempDir = folder.newFolder(),
        base = "https://drive.test/".toHttpUrl(),
    )

    /** Запись, чтение, замена тем же id, список, вложения, удаление. */
    @Test
    fun roundTrip() {
        val cloud = storage()
        assertTrue(cloud.write("d1.inlybak") { it.write(byteArrayOf(1, 2)) })
        assertTrue(cloud.write("inly-media/abc") { it.write(byteArrayOf(9)) })
        val id = drive.files.values.single { it.name == "d1.inlybak" }.id
        assertTrue(cloud.write("d1.inlybak") { it.write(byteArrayOf(3)) })
        assertEquals(id, drive.files.values.single { it.name == "d1.inlybak" }.id)
        assertTrue(drive.files.values.all { it.parent == "appDataFolder" })

        // Новый экземпляр (новый телефон) видит то же, список — постранично.
        val fresh = storage()
        assertArrayEquals(byteArrayOf(3), fresh.open("d1.inlybak")!!.use { it.readBytes() })
        assertEquals(listOf("d1.inlybak"), fresh.backups())
        assertEquals(setOf("abc"), fresh.mediaNames())
        assertNull(fresh.open("d2.inlybak"))
        fresh.delete("inly-media/abc")
        assertEquals(emptySet<String>(), storage().mediaNames())
        assertTrue(drive.listPages > 2)
        assertFalse(fresh.unauthorized)
    }

    /** Токен отвергнут — запись не удалась, флаг `unauthorized` поднят. */
    @Test
    fun unauthorized() {
        val cloud = storage(token = "expired")
        assertFalse(cloud.write("d1.inlybak") { it.write(byteArrayOf(1)) })
        assertTrue(cloud.unauthorized)
    }

    /** Фейковый Drive v3: list (страница по 1 файлу), get alt=media, resumable POST/PATCH + PUT, DELETE. */
    private class FakeDrive : Interceptor {
        data class DriveFile(val id: String, val name: String, val parent: String, var body: ByteArray)

        val files = linkedMapOf<String, DriveFile>()
        var listPages = 0
        private val sessions = mutableMapOf<String, Pair<String?, String?>>()
        private var next = 0

        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            if (request.header("Authorization") != "Bearer $TOKEN") return reply(chain, 401, "{}")
            val url = request.url
            val segments = url.pathSegments
            val body = request.body?.let { Buffer().also(it::writeTo).readByteArray() }
            return when {
                url.host == "upload.session" -> {
                    val (id, name) = sessions.getValue(segments.last())
                    val file = id?.let(files::getValue)
                        ?: DriveFile("f${next++}", name!!, "appDataFolder", ByteArray(0)).also { files[it.id] = it }
                    file.body = body!!
                    reply(chain, 200, """{"id":"${file.id}"}""")
                }
                segments.first() == "upload" -> {
                    val id = segments.getOrNull(4)
                    val meta = Json.parseToJsonElement(body!!.decodeToString()).jsonObject
                    if (id == null) {
                        assertEquals("appDataFolder", meta["parents"]!!.jsonArray.single().jsonPrimitive.content)
                    }
                    val key = "s${next++}"
                    sessions[key] = id to meta["name"]?.jsonPrimitive?.content
                    reply(chain, 200, "{}", location = "https://upload.session/$key")
                }
                request.method == "DELETE" -> reply(chain, 204, "").also { files.remove(segments.last()) }
                segments.size == 4 -> reply(chain, 200, files.getValue(segments.last()).body)
                else -> list(chain, url.queryParameter("pageToken")?.toInt() ?: 0)
            }
        }

        private fun list(chain: Interceptor.Chain, page: Int): Response {
            assertEquals("appDataFolder", chain.request().url.queryParameter("spaces"))
            listPages++
            val all = files.values.toList()
            val json = buildJsonObject {
                put(
                    "files",
                    buildJsonArray {
                        all.getOrNull(page)?.let { file ->
                            add(
                                buildJsonObject {
                                    put("id", file.id)
                                    put("name", file.name)
                                },
                            )
                        }
                    },
                )
                if (page + 1 < all.size) put("nextPageToken", "${page + 1}")
            }
            return reply(chain, 200, json.toString())
        }

        private fun reply(chain: Interceptor.Chain, code: Int, body: String, location: String? = null) =
            reply(chain, code, body.encodeToByteArray(), location)

        private fun reply(chain: Interceptor.Chain, code: Int, body: ByteArray, location: String? = null) =
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("x")
                .apply { location?.let { header("Location", it) } }
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
    }

    private companion object {
        const val TOKEN = "good"
    }
}
