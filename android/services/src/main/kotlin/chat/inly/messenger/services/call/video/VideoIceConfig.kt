/*
 * VideoIceConfig.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: ICE-серверы звонка из `GET /v1/calls/:id/ice_servers` — адреса STUN/TURN с кредами, сколько ждать
 * соединения ICE до видео через реле и можно ли на реле переходить.
 * Зачем: TURN Cloudflare и coturn (`turn.inly.chat`) выдаёт сервер (креды короткоживущие), таймаут — настройка
 * сервера (`ICE_TIMEOUT_S`), а не число в коде.
 * Связи: HttpCallBackend (разбор), VideoCallSession → WebRtcVideoMedia (RTCConfiguration); аналог на iOS —
 * VideoIceConfig.swift.
 */

package chat.inly.messenger.services.call.video

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject

/**
 * ICE-серверы звонка.
 *
 * @property servers серверы по порядку (STUN, затем TURN Cloudflare и coturn).
 * @property iceTimeoutSeconds сколько ждать соединения ICE, секунд, прежде чем молча перейти на видео через реле.
 * @property relayFallback сервер разрешает видео через реле.
 */
internal data class VideoIceConfig(
    val servers: List<Server>,
    val iceTimeoutSeconds: Int = VideoTuning.ICE_TIMEOUT_SECONDS,
    val relayFallback: Boolean = true,
) {
    /**
     * Один сервер ICE.
     *
     * @property urls адреса `stun:` / `turn:` / `turns:`.
     * @property username имя TURN; у STUN нет.
     * @property credential пароль TURN; у STUN нет.
     */
    data class Server(val urls: List<String>, val username: String? = null, val credential: String? = null)

    /** Запасной вариант и разбор. */
    companion object {
        /** Без сервера: только публичный STUN (P2P за простым NAT; дальше — реле). */
        fun fallback(): VideoIceConfig = VideoIceConfig(listOf(Server(VideoTuning.FALLBACK_STUN)))

        /** Разбор ответа сервера [text]; серверы без адресов пропускаются; `null` — тело не объект. */
        fun parse(text: String): VideoIceConfig? {
            // Объект ответа; мусор — не конфигурация.
            val json = try {
                Json.parseToJsonElement(text).jsonObject
            } catch (_: IllegalArgumentException) {
                return null
            }
            // Записи `ice_servers`: адреса — массив или одна строка.
            val servers = (json["ice_servers"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.toServer() }
            return VideoIceConfig(
                servers = servers,
                iceTimeoutSeconds = (json["ice_timeout_s"] as? JsonPrimitive)?.doubleOrNull?.toInt()?.takeIf { it > 0 }
                    ?: VideoTuning.ICE_TIMEOUT_SECONDS,
                relayFallback = (json["relay_fallback"] as? JsonPrimitive)?.booleanOrNull ?: true,
            )
        }

        /** Сервер из записи; `null` — адресов нет. */
        private fun JsonObject.toServer(): Server? {
            // Адреса записи.
            val urls = when (val raw = this["urls"]) {
                is JsonArray -> raw.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                is JsonPrimitive -> listOfNotNull(raw.contentOrNull)
                else -> emptyList()
            }
            if (urls.isEmpty()) return null
            return Server(
                urls = urls,
                username = (this["username"] as? JsonPrimitive)?.contentOrNull,
                credential = (this["credential"] as? JsonPrimitive)?.contentOrNull,
            )
        }
    }
}
