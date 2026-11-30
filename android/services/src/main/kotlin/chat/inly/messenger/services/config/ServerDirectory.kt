/*
 * ServerDirectory.kt
 * Inly Android · Services · Конфиг сервера
 *
 * Что делает: знает, на какой адрес сервера сейчас ходить. Держит последний валидный подписанный конфиг (кэш
 * переживает перезапуск), перебирает его `servers` по `priority`: обновление конфига идёт по списку, пока кто-то не
 * ответит; сетевой сбой обычного запроса переключает на следующий адрес. Обновление — при старте и раз в 6 ч.
 * Зачем: прямой inly.chat (Россия) и поддомен через Cloudflare (Европа) — один сервер двумя путями (ADR-030);
 * список меняется без релиза (C-0010). Без конфига — адрес по умолчанию https://inly.chat.
 * Связи: ConfigVerifier, ConfigCache, ServicesGraph (адрес для HttpBackendClient и настроек);
 * iOS — ServerDirectory.swift.
 */

package chat.inly.messenger.services.config

import chat.inly.messenger.core.constants.AppLinks
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.core.util.WallClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Каталог адресов сервера.
 *
 * @property cache кэш конфига.
 * @property fetch `GET <адрес>/v1/config`: тело удачного ответа или `null` (сеть, отказ).
 * @property clock часы для срока годности.
 * @property verifier проверка подписи.
 * @property defaultUrl адрес, пока нет валидного конфига.
 */
internal class ServerDirectory(
    private val cache: ConfigCache,
    private val fetch: suspend (String) -> String?,
    private val clock: WallClock,
    private val verifier: ConfigVerifier = ConfigVerifier(),
    private val defaultUrl: String = AppLinks.DEFAULT_BACKEND_ADDRESS,
) {
    /** Принятый конфиг (`null` — нет). */
    private var config: ConfigPayload? = null

    /** Один refresh за раз. */
    private val mutex = Mutex()

    /** Текущий адрес. */
    private val active = MutableStateFlow(defaultUrl)

    /** Адрес, на который сейчас ходят запросы. */
    val activeUrl: StateFlow<String> = active.asStateFlow()

    /** Принятый конфиг (флаги, пределы, TURN) или `null`. */
    val current: ConfigPayload? get() = config

    /** Адреса по порядку: из конфига или один адрес по умолчанию. */
    private val candidates: List<String> get() = config?.orderedUrls ?: listOf(defaultUrl)

    /** Читает кэш: валидный и не просроченный конфиг ставит первый адрес; иначе — адрес по умолчанию. */
    suspend fun load() {
        // Кэшированный конфиг, если он ещё годен.
        val cached = cache.read()?.let { verifier.verify(it, clock.nowEpochSeconds()) } ?: return
        config = cached
        active.value = cached.orderedUrls.first()
    }

    /**
     * Обновляет конфиг: спрашивает адреса по порядку, первый ответ с валидной подписью принимается (если он не старше
     * кэшированного) и его адрес становится текущим. Никто не ответил — остаётся прежнее.
     *
     * @return конфиг принят.
     */
    suspend fun refresh(): Boolean = mutex.withLock {
        // Первый адрес по порядку, ответивший годным конфигом, и этот ответ.
        val answer = candidates.firstNotNullOfOrNull { url -> answer(url)?.let { url to it } }
        if (answer == null) {
            AppLog.note("конфиг сервера: не обновлён")
            return@withLock false
        }
        // Адрес и принятый ответ.
        val (url, accepted) = answer
        config = accepted.second
        cache.write(accepted.first)
        active.value = if (url in accepted.second.orderedUrls) url else accepted.second.orderedUrls.first()
        true
    }

    /** Ответ адреса [url]: текст и проверенный payload, если он не старше принятого; иначе `null`. */
    private suspend fun answer(url: String): Pair<String, ConfigPayload>? {
        // Тело ответа этого адреса.
        val body = fetch(url) ?: return null
        // Проверенный payload.
        val payload = verifier.verify(body, clock.nowEpochSeconds()) ?: return null
        return if (payload.issuedAt < (config?.issuedAt ?: 0)) null else body to payload
    }

    /** Сетевой сбой запроса на [url]: если это текущий адрес, переключиться на следующий по кругу. */
    fun reportNetworkFailure(url: String) {
        // Адреса и место текущего среди них.
        val list = candidates
        val current = active.value
        if (list.size < 2 || !url.startsWith(current)) return
        // Следующий адрес по кругу.
        val next = list[(list.indexOf(current) + 1).mod(list.size)]
        if (active.compareAndSet(current, next)) AppLog.note("сервер недоступен: следующий адрес из конфига")
    }

    /** Обновление при старте и раз в [periodMillis] (6 ч); живёт, пока не отменена корутина вызова. */
    suspend fun keepFresh(periodMillis: Long = REFRESH_PERIOD_MILLIS) {
        load()
        while (true) {
            refresh()
            delay(periodMillis)
        }
    }

    /** Постоянные значения. */
    companion object {
        /** Период обновления конфига: 6 ч. */
        const val REFRESH_PERIOD_MILLIS: Long = 6L * 60 * 60 * 1000
    }
}
