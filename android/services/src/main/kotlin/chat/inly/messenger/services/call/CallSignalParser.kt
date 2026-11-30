/*
 * CallSignalParser.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: разбирает текстовый кадр реле в CallSignal; ничего не бросает — мусор и неизвестные типы дают `null`.
 * Зачем: сервер может добавить поля и сообщения (видео, чат гостя, будущие), и старая сборка не должна ронять звонок.
 * Связи: читает CallSignalClient; результат — CallSignal и CallServerState; примеры контракта — фикстуры
 * `calls.state.response`. Аналог на iOS — CallSignal.parse и CallServerState.init(json:).
 */

package chat.inly.messenger.services.call

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/** Разбор сообщений реле и состояния звонка. */
internal object CallSignalParser {
    /** Сигнал из текста [text]; `null` — не JSON, служебное (`pong`) или тип, которого приложение не знает. */
    fun parse(text: String): CallSignal? {
        // Объект сообщения; не объект и не JSON — не сигнал.
        val json = parseObject(text) ?: return null
        return when (json.string("type")) {
            "hello" -> CallSignal.Hello(json.string("leg").orEmpty(), state(json))
            "state" -> CallSignal.State(state(json))
            "free_limit_warning", "max_duration_warning" ->
                CallSignal.Warning(json.string("type").orEmpty(), json.int("seconds_left"))
            "error" -> CallSignal.Error(json.string("code").orEmpty())
            else -> peerSignal(json)
        }
    }

    /** События собеседника: подключился, вернулся, оборвался, удержание, «звук выкл.»; остальное — `null`. */
    private fun peerSignal(json: JsonObject): CallSignal? = when (json.string("type")) {
        "peer_joined" -> CallSignal.PeerJoined(restored = false)
        "peer_restored" -> CallSignal.PeerJoined(restored = true)
        "peer_degraded" -> CallSignal.PeerDegraded
        "peer_hold" -> CallSignal.PeerHold(on = true)
        "peer_resume" -> CallSignal.PeerHold(on = false)
        "peer_mute" -> CallSignal.PeerMute(json.bool("on"))
        else -> videoSignal(json)
    }

    /** События видео (этап G): камера собеседника, предложение, ответ, кандидат ICE, запрос ключевого кадра. */
    private fun videoSignal(json: JsonObject): CallSignal? = when (json.string("type")) {
        "video" -> CallSignal.Video(json.bool("on"), json.string("transport"))
        "sdp_offer" -> json.string("sdp")?.let { CallSignal.SdpOffer(it) }
        "sdp_answer" -> json.string("sdp")?.let { CallSignal.SdpAnswer(it) }
        "ice" -> json.string("candidate")?.let { CallSignal.Ice(it, json.string("mid"), json.int("index")) }
        "keyframe" -> CallSignal.Keyframe
        else -> null
    }

    /** Состояние звонка из ответа `GET /v1/calls/:id`; `null` — тело не объект. */
    fun state(text: String): CallServerState? = parseObject(text)?.let(::state)

    /** Состояние звонка из объекта [json] (поля `hello`, `state`, `GET /v1/calls/:id`). */
    fun state(json: JsonObject): CallServerState = CallServerState(
        state = json.string("state").orEmpty(),
        reason = json.string("reason") ?: json.string("end_reason"),
        answeredAt = json.long("answered_at"),
        maxSeconds = json.int("max_seconds"),
        chargedCents = json.int("charged_cents"),
        contactId = json.string("contact_id"),
        isVideo = json.string("kind") == "video",
        videoTransport = (json["video"] as? JsonObject)?.string("transport"),
        videoPeerOn = (json["video"] as? JsonObject)?.bool("peer_on") ?: false,
    )

    /** Объект из текста [text]; `null` — не JSON-объект. */
    private fun parseObject(text: String): JsonObject? = try {
        Json.parseToJsonElement(text).jsonObject
    } catch (_: IllegalArgumentException) {
        null
    }

    /** Строка поля [key] или `null`. */
    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    /** Целое поле [key]; нет поля — 0. */
    private fun JsonObject.int(key: String): Int = (this[key] as? JsonPrimitive)?.intOrNull ?: 0

    /** Длинное целое поле [key] или `null`. */
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull

    /** Логическое поле [key]; нет поля — `false`. */
    private fun JsonObject.bool(key: String): Boolean = boolOrNull(key) ?: false

    /** Логическое поле [key] или `null`. */
    private fun JsonObject.boolOrNull(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
}
