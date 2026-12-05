/*
 * LinkPreviewLoader.kt
 * Inly Android · Services · Превью ссылок
 *
 * Что делает: открывает ссылку прямо с устройства отправителя (не через сервер Inly) с ограничениями протокола —
 * только https, без локальных адресов, ≤3 перенаправлений, 5 с на всё, HTML ≤1 МБ, картинка ≤2 МБ, без cookie —
 * и отдаёт поля превью и байты картинки.
 * Зачем: ADR-073 — превью строит отправитель, сервер ссылку не видит, получатель по ссылке ничего не грузит.
 * Связи: разбирает LinkPreviewHtml; зовёт LinkPreviewDrafts; модуль общий с десктопом; аналог на iOS —
 * LinkPreviewLoader.swift.
 */

package chat.inly.messenger.services.linkpreview

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.messages.LinkPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.nio.charset.Charset
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Загруженное превью.
 *
 * @property preview поля превью (`image` — ещё `false`: картинку кладёт отправка).
 * @property image байты картинки как отдал сайт; `null` — без картинки.
 */
public class LoadedLinkPreview(
    public val preview: LinkPreview,
    public val image: ByteArray?,
)

/** Загрузка превью ссылки. */
public interface LinkPreviewLoader {
    /** Превью ссылки [url] (как в тексте); не вышло или нечего показать — `null`. */
    public suspend fun load(url: String): LoadedLinkPreview?
}

/** Загрузка через OkHttp со своим клиентом: без cookie, без кэша, со своей проверкой адресов. */
public class HttpLinkPreviewLoader internal constructor(
    private val dns: Dns,
    private val totalMillis: Long,
) : LinkPreviewLoader {
    public constructor() : this(PublicDns(Dns.SYSTEM), TOTAL_MILLIS)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .dns(dns)
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(totalMillis, TimeUnit.MILLISECONDS)
        .build()

    override suspend fun load(url: String): LoadedLinkPreview? = withContext(Dispatchers.IO) {
        withTimeoutOrNull(totalMillis) {
            runCatching { fetch(url) }
                .onFailure { AppLog.note("превью ссылки: не загрузилось (${it.javaClass.simpleName})") }
                .getOrNull()
        }
    }

    private fun fetch(link: String): LoadedLinkPreview? {
        val start = allowed(link) ?: return null
        val (finalUrl, html) = page(start) ?: return null
        val page = LinkPreviewHtml.parse(html, finalUrl.toString())
        if (page.title == null && page.description == null) return null
        val preview = LinkPreview(url = link, title = page.title, description = page.description, site = page.site)
        val image = page.imageUrl?.let { allowed(it) }?.let(::image)
        return LoadedLinkPreview(preview, image)
    }

    /** Страница: перенаправления по одному (каждое — снова проверка), HTML до `</head>` и не больше предела. */
    private fun page(start: HttpUrl): Pair<HttpUrl, String>? {
        var next: HttpUrl? = start
        var hops = 0
        var page: Pair<HttpUrl, String>? = null
        while (next != null && hops <= MAX_REDIRECTS) {
            val url: HttpUrl = next
            next = null
            call(url, "text/html,application/xhtml+xml").use { response ->
                next = redirect(url, response)
                if (!response.isRedirect) page = html(url, response)
            }
            hops++
        }
        return page
    }

    /** Куда перенаправляет [response] с [url], если адрес годен; не перенаправление — `null`. */
    private fun redirect(url: HttpUrl, response: Response): HttpUrl? =
        response.takeIf { it.isRedirect }?.header("Location")?.let { url.resolve(it) }?.let { allowed(it.toString()) }

    /** HTML ответа [response] по адресу [url]; не успех или не HTML — `null`. */
    private fun html(url: HttpUrl, response: Response): Pair<HttpUrl, String>? {
        val type = response.body.contentType()
        val isHtml = type == null || type.subtype == "html" || type.subtype == "xhtml+xml"
        if (!response.isSuccessful || !isHtml) return null
        val bytes = read(response, HTML_MAX_BYTES, stopAtHead = true)
        return url to String(bytes, charset(type?.charset(), bytes))
    }

    /** Картинка: прямой ответ с типом image, не больше предела; по перенаправлениям не идём. */
    private fun image(url: HttpUrl): ByteArray? = call(url, "image/*").use { response ->
        val type = response.body.contentType()
        if (!response.isSuccessful || type?.type != "image") return null
        if (response.body.contentLength() > IMAGE_MAX_BYTES) return null
        read(response, IMAGE_MAX_BYTES, stopAtHead = false).takeIf { it.isNotEmpty() && it.size < IMAGE_MAX_BYTES }
    }

    private fun call(url: HttpUrl, accept: String): Response = client.newCall(
        Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", accept)
            .header("Accept-Language", Locale.getDefault().language.ifEmpty { "en" })
            .build(),
    ).execute()

    /** Тело не длиннее [limit]; HTML — до конца `</head>`. */
    private fun read(response: Response, limit: Int, stopAtHead: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER)
        response.body.byteStream().use { input ->
            var done = false
            while (!done && out.size() < limit) {
                val count = input.read(buffer, 0, minOf(buffer.size, limit - out.size()))
                if (count > 0) out.write(buffer, 0, count)
                done = count < 0 || (stopAtHead && headEnds(buffer, count))
            }
        }
        return out.toByteArray()
    }

    /** В прочитанном куске есть `</head`. */
    private fun headEnds(buffer: ByteArray, count: Int): Boolean =
        String(buffer, 0, count, Charsets.ISO_8859_1).contains("</head", ignoreCase = true)

    /** Кодировка: из заголовка, иначе из `<meta charset>`, иначе UTF-8. */
    private fun charset(declared: Charset?, bytes: ByteArray): Charset {
        if (declared != null) return declared
        val head = String(bytes, 0, minOf(bytes.size, CHARSET_SNIFF), Charsets.ISO_8859_1)
        val name = CHARSET.find(head)?.groupValues?.get(1)
        return name?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
    }

    /** Значения загрузки (protocol/e2e.md § «Превью ссылок»). */
    internal companion object {
        const val TOTAL_MILLIS = 5_000L
        const val MAX_REDIRECTS = 3
        const val HTML_MAX_BYTES = 1024 * 1024
        const val IMAGE_MAX_BYTES = 2 * 1024 * 1024
        const val USER_AGENT = "Mozilla/5.0 (compatible; InlyLinkPreview/1)"
        private const val BUFFER = 16 * 1024
        private const val CHARSET_SNIFF = 4_096
        private val CHARSET = Regex("<meta[^>]+charset=[\"']?([A-Za-z0-9_-]+)", RegexOption.IGNORE_CASE)

        /** Адрес годен для загрузки: https, хост — имя (не IP-литерал), не локальное имя. */
        fun allowed(link: String): HttpUrl? {
            val url = link.toHttpUrlOrNull() ?: return null
            if (!url.isHttps) return null
            val host = url.host.lowercase()
            val literal = host.contains(':') || host.all { it.isDigit() || it == '.' }
            val local = host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local") ||
                host.endsWith(".internal") || !host.contains('.')
            return url.takeUnless { literal || local }
        }
    }
}

/** Разрешение имён без локальных адресов: хоть один частный, петлевой или служебный адрес — отказ. */
internal class PublicDns(private val inner: Dns) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = inner.lookup(hostname)
        if (addresses.isEmpty() || addresses.any(::isPrivate)) {
            throw UnknownHostException("$hostname: не публичный адрес")
        }
        return addresses
    }

    /** Адреса, куда превью не ходит. */
    companion object {
        private const val BYTE = 0xFF
        private const val CGNAT_FIRST = 100
        private val CGNAT_SECOND = 64..127
        private const val MULTICAST_FIRST = 224
        private const val ULA_MASK = 0xFE
        private const val ULA_PREFIX = 0xFC

        /** Частный, петлевой, локальный, групповой или CGNAT (100.64/10), уникальный локальный IPv6 (fc00::/7). */
        fun isPrivate(address: InetAddress): Boolean {
            val special = listOf(
                address.isAnyLocalAddress,
                address.isLoopbackAddress,
                address.isLinkLocalAddress,
                address.isSiteLocalAddress,
                address.isMulticastAddress,
            )
            if (special.any { it }) return true
            val bytes = address.address
            return when (address) {
                is Inet4Address -> {
                    val first = bytes[0].toInt() and BYTE
                    val second = bytes[1].toInt() and BYTE
                    first == 0 || (first == CGNAT_FIRST && second in CGNAT_SECOND) || first >= MULTICAST_FIRST
                }
                is Inet6Address -> (bytes[0].toInt() and ULA_MASK) == ULA_PREFIX
                else -> true
            }
        }
    }
}
