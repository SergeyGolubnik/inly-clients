/*
 * LinkPreviewLiveManualTest.kt
 * Inly Android · Services · Ручная проверка превью ссылок
 *
 * Что проверяет: загрузку превью настоящих сайтов (перенаправления, кодировки, картинки). Ходит в интернет, поэтому
 * запускается только с `INLY_LIVE=1`: `INLY_LIVE=1 ./gradlew :services:testDebugUnitTest --tests '*LinkPreviewLive*'`.
 */

package chat.inly.messenger.services.linkpreview

import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

class LinkPreviewLiveManualTest {
    @Test
    fun realSites() = runBlocking {
        assumeTrue(System.getenv("INLY_LIVE") == "1")
        val loader = HttpLinkPreviewLoader()
        for (url in System.getenv("INLY_URLS").orEmpty().split(' ').filter { it.isNotBlank() }) {
            val loaded = loader.load(url)
            println("LIVE $url → ${loaded?.preview} image=${loaded?.image?.size}")
        }
    }
}
