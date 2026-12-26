/*
 * StickerServiceTest.kt
 * Inly Android · Services · Стикеры · тесты
 *
 * Что проверяет: базовый набор из ресурсов, загрузку набора целиком (zip), отказ на чужие файлы в архиве и
 *   неверный манифест, паузу после неудачи, недавние на диске (C-0072, ADR-079).
 */

package chat.inly.messenger.services.stickers

import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class StickerServiceTest {
    private val webp = byteArrayOf(1, 2, 3)

    private fun manifest(id: String, v: Int, vararg ids: String): String =
        """{"id":"$id","v":$v,"title":{"ru":"Котики"},"cover":"${ids.first()}","stickers":[""" +
            ids.joinToString(",") { """{"i":"$it","e":"🐱"}""" } + "]}"

    private fun zip(files: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((name, data) in files) {
                z.putNextEntry(ZipEntry(name))
                z.write(data)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /** Сервер с одним набором `cats` v2. */
    private class Server(var zip: ByteArray?, var fail: Boolean = false) : StickerBackend {
        var catalogCalls = 0
        override suspend fun catalog(): BackendResult<List<StickerPackInfoDto>> {
            catalogCalls++
            return if (fail) {
                BackendResult.Failure(BackendError.Malformed)
            } else {
                BackendResult.Success(listOf(StickerPackInfoDto("cats", 2, mapOf("ru" to "Котики"), "a", 2, 100)))
            }
        }

        override suspend fun pack(pack: String, v: Int): BackendResult<ByteArray?> = BackendResult.Success(zip)
    }

    private val base = mapOf(
        "manifest.json" to manifest("inly", 1, "hello", "love").toByteArray(),
        "hello.webp" to webp,
    )

    private fun service(
        dir: File,
        server: StickerBackend,
        scope: TestScope,
        clock: () -> Long = { 0L },
    ) = StickerService(
        { base[it]?.inputStream() },
        dir,
        server,
        scope,
        StandardTestDispatcher(scope.testScheduler),
        clock,
    )

    @Test
    fun `базовый набор из ресурсов, картинка по ссылке, нет картинки — null`() = runTest {
        val store = service(Files.createTempDirectory("st").toFile(), Server(null), this)
        val pack = store.packs.value.single()
        assertEquals("inly", pack.id)
        assertEquals(ChatSticker("inly", "hello", "🐱"), pack.cover)
        assertArrayEquals(webp, store.image(ChatSticker("inly", "hello", "👋")))
        assertNull(store.image(ChatSticker("inly", "love", "❤️")))
        assertNull(store.image(ChatSticker("inly", "nope", "❤️")))
        assertNull(store.image(ChatSticker("cats", "a", "🐱")))
        assertTrue(store.ensure("inly"))
    }

    @Test
    fun `чужой набор качается целиком и переживает перезапуск`() = runTest {
        val dir = Files.createTempDirectory("st").toFile()
        val archive = zip(
            mapOf(
                "manifest.json" to manifest("cats", 2, "a", "b").toByteArray(),
                "a.webp" to webp,
                "b.webp" to webp,
                "../evil.webp" to webp,
                "x.txt" to webp,
            ),
        )
        val store = service(dir, Server(archive), this)
        assertTrue(store.ensure("cats"))
        assertArrayEquals(webp, store.image(ChatSticker("cats", "b", "🐱")))
        assertFalse(File(dir, "evil.webp").exists())
        assertFalse(File(dir, "cats/2/x.txt").exists())
        val again = service(dir, Server(null), this)
        assertEquals(listOf("inly", "cats"), again.packs.value.map { it.id })
        assertEquals("Котики", again.packs.value.last().title("ru"))
    }

    @Test
    fun `архив без картинки или с чужим манифестом не принимается, повтор — не раньше минуты`() = runTest {
        val dir = Files.createTempDirectory("st").toFile()
        var now = 0L
        val server = Server(
            zip(
                mapOf(
                    "manifest.json" to manifest("cats", 2, "a", "b").toByteArray(),
                    "a.webp" to webp,
                ),
            ),
        )
        val store = service(dir, server, this) { now }
        assertFalse(store.ensure("cats"))
        assertFalse(store.ensure("cats"))
        assertEquals(1, server.catalogCalls)
        now = 61_000L
        server.zip = zip(mapOf("manifest.json" to manifest("dogs", 2, "a").toByteArray(), "a.webp" to webp))
        assertFalse(store.ensure("cats"))
        assertEquals(2, server.catalogCalls)
        assertFalse(store.ensure("Bad"))
        assertEquals(listOf("inly"), store.packs.value.map { it.id })
    }

    @Test
    fun `недавние — новые первыми, без повторов, на диске`() = runTest {
        val dir = Files.createTempDirectory("st").toFile()
        val store = service(dir, Server(null), this)
        val hello = ChatSticker("inly", "hello", "👋")
        val love = ChatSticker("inly", "love", "❤️")
        store.used(hello)
        store.used(love)
        store.used(hello)
        assertEquals(listOf(hello, love), store.recent.value)
        advanceUntilIdle()
        assertEquals(listOf(hello, love), service(dir, Server(null), this).recent.value)
    }

    /** Заголовок PNG [side]×[side]; [salt] делает картинки разными. */
    private fun png(side: Int, salt: Int = 0): ByteArray = ByteArray(64).also { b ->
        byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 13, 73, 72, 68, 82).copyInto(b)
        b[18] = (side shr 8).toByte()
        b[19] = side.toByte()
        b[22] = (side shr 8).toByte()
        b[23] = side.toByte()
        b[60] = salt.toByte()
    }

    @Test
    fun `свои — хранятся на диске, повтор поднимается, удаление чистит недавние (C-0126)`() = runTest {
        val dir = Files.createTempDirectory("st").toFile()
        val store = service(dir, Server(null), this)
        val first = checkNotNull(store.addOwn(png(512), "😎"))
        val second = checkNotNull(store.addOwn(png(512, salt = 1), "🐱"))
        assertEquals(listOf(second, first), store.own.value)
        assertTrue(first.isOwn && first.isValid)
        // Та же картинка — не второй стикер, а прежний наверху с новым эмодзи.
        val again = checkNotNull(store.addOwn(png(512), "🔥"))
        assertEquals(first.id, again.id)
        assertEquals(listOf(again, second), store.own.value)
        assertArrayEquals(png(512), store.image(again))
        store.used(again)
        advanceUntilIdle()
        // После перезапуска всё на месте, набором с сервера «Мои» не считаются.
        val reopened = service(dir, Server(null), this)
        assertEquals(listOf(again, second), reopened.own.value)
        assertEquals(listOf("inly"), reopened.packs.value.map { it.id })
        assertFalse(reopened.ensure("my"))
        reopened.removeOwn(again.id)
        advanceUntilIdle()
        assertEquals(listOf(second), reopened.own.value)
        assertTrue(reopened.recent.value.isEmpty())
        assertNull(reopened.image(again))
    }

    @Test
    fun `свои — не картинка, слишком большая и без эмодзи не берутся (C-0126)`() = runTest {
        val store = service(Files.createTempDirectory("st").toFile(), Server(null), this)
        assertNull(store.addOwn(ByteArray(64), "😎"))
        assertNull(store.addOwn(png(2048), "😎"))
        assertNull(store.addOwn(png(512), " "))
        assertNull(store.addOwn(png(512).copyOf(1024 * 1024 + 1), "😎"))
        assertTrue(store.own.value.isEmpty())
    }

    @Test
    fun `размеры WebP базового набора читаются по заголовку (C-0126)`() {
        val file = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "design/stickers/inly/hello.webp") }.first { it.isFile }
        assertEquals(StickerPicture("image/webp", 512, 512), StickerPicture.of(file.readBytes()))
    }
}
