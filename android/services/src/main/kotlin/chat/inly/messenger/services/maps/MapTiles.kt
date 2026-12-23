/*
 * MapTiles.kt
 * Inly Android · Services · Карта
 *
 * Что делает: загружает растровые плитки карты и держит их в дисковом кэше по срокам поставщика.
 * Зачем: поставщик карты узнаёт только IP и видимую область: ни чата, ни имени в запросе нет (C-0118, ADR-106).
 * Связи: адрес — `map_tiles` конфига или OpenStreetMap; рисует InlyTileMap на телефоне и компьютере.
 */

package chat.inly.messenger.services.maps

import chat.inly.messenger.services.config.ConfigMapTiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Поставщик плиток.
 *
 * @property url https-шаблон с {z}, {x} и {y}.
 * @property attribution подпись, всегда видна на карте.
 */
public data class MapTileSource(val url: String, val attribution: String) {
    /** Значения по умолчанию. */
    public companion object {
        /** OpenStreetMap: без ключа, подпись обязательна. */
        public val OPEN_STREET_MAP: MapTileSource = MapTileSource(
            url = "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
            attribution = "© OpenStreetMap contributors",
        )

        /** Поставщик из конфига; неверный адрес — OpenStreetMap. */
        public fun of(url: String?, attribution: String?): MapTileSource {
            val good = url != null && !attribution.isNullOrBlank() && url.startsWith("https://") &&
                listOf("{z}", "{x}", "{y}").all(url::contains)
            return if (good) MapTileSource(url.orEmpty(), attribution.orEmpty()) else OPEN_STREET_MAP
        }
    }
}

/**
 * Плитки карты.
 *
 * @property source поставщик сейчас.
 * @param cacheDir папка кэша: система вправе её очистить.
 * @param io диспетчер чтения.
 */
public class MapTiles internal constructor(
    private val source: () -> MapTileSource,
    cacheDir: File,
    private val io: CoroutineDispatcher,
) {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(cacheDir, CACHE_BYTES))
        // Правила OSM: не больше двух соединений.
        .dispatcher(Dispatcher().apply { maxRequestsPerHost = MAX_REQUESTS })
        .callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    /** Подпись поставщика. */
    public val attribution: String get() = source().attribution

    /** Картинка плитки [x], [y] масштаба [zoom]; `null` — нет сети или плитки. */
    public suspend fun load(zoom: Int, x: Int, y: Int): ByteArray? {
        val url = source().url.replace("{z}", "$zoom").replace("{x}", "$x").replace("{y}", "$y")
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        return try {
            withContext(io) {
                client.newCall(request).await()?.use { if (it.isSuccessful) it.body.bytes() else null }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            null
        }
    }

    private suspend fun Call.await(): Response? = suspendCancellableCoroutine { waiting ->
        waiting.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (waiting.isActive) waiting.resume(null)
            }

            override fun onResponse(call: Call, response: Response) {
                waiting.resume(response) { _, value, _ -> value.close() }
            }
        })
    }

    /** Сборка для телефона и компьютера. */
    internal companion object {
        /** Плитки с поставщиком из конфига [config]; пока его нет — OpenStreetMap; кэш — в папке [folder]. */
        fun of(config: () -> ConfigMapTiles?, folder: File, io: CoroutineDispatcher): MapTiles =
            MapTiles({ config().let { MapTileSource.of(it?.url, it?.attribution) } }, File(folder, "map_tiles"), io)

        /** Имя приложения по правилам OSM; версии телефона и человека в нём нет. */
        private const val USER_AGENT = "InlyMessenger/1.0 (+https://inly.chat)"
        private const val CACHE_BYTES = 50L * 1024 * 1024
        private const val MAX_REQUESTS = 2
        private const val TIMEOUT_SECONDS = 20L
    }
}
