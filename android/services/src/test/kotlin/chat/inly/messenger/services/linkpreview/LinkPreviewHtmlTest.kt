/*
 * LinkPreviewHtmlTest.kt
 * Inly Android · Services · Тесты превью ссылок
 *
 * Что проверяет: первую ссылку в тексте и разбор заголовка страницы по общим векторам
 * `protocol/vectors/link-preview/cases.json` (те же гоняет iOS) и годность превью для текста (C-0053, ADR-073).
 */

package chat.inly.messenger.services.linkpreview

import chat.inly.messenger.models.messages.LinkPreview
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LinkPreviewHtmlTest {
    @Test
    fun firstLinkFollowsVectors() {
        for (case in cases()["first_link"]!!.jsonArray) {
            val text = case.jsonObject.string("text")
            assertEquals(text, case.jsonObject.string("link"), LinkPreview.firstLink(text))
        }
    }

    @Test
    fun htmlFollowsVectors() {
        for (case in cases()["html"]!!.jsonArray) {
            val item = case.jsonObject
            val page = LinkPreviewHtml.parse(item.string("html")!!, item.string("base")!!)
            val expect = item["expect"]!!.jsonObject
            val name = item.string("name")
            assertEquals(name, expect.string("t"), page.title)
            assertEquals(name, expect.string("d"), page.description)
            assertEquals(name, expect.string("s"), page.site)
            assertEquals(name, expect.string("img"), page.imageUrl)
        }
    }

    @Test
    fun previewFitsOnlyTextWithItsLink() {
        val preview = LinkPreview(url = "https://example.org/a", title = "T")
        assertTrue(preview.fits("смотри https://example.org/a"))
        assertFalse(preview.fits("ссылку убрали"))
        assertFalse(preview.copy(title = null).fits("https://example.org/a"))
    }

    private fun JsonObject.string(key: String): String? =
        this[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content

    /** Векторы: от папки модуля вверх до корня репозитория. */
    private fun cases(): Map<String, JsonElement> {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val file = File(dir, "protocol/vectors/link-preview/cases.json")
            if (file.isFile) return Json.parseToJsonElement(file.readText()).jsonObject
            dir = dir.parentFile
        }
        error("не найден protocol/vectors/link-preview/cases.json")
    }
}
