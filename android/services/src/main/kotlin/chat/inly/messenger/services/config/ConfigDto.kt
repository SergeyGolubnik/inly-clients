/*
 * ConfigDto.kt
 * Inly Android · Services · Конфиг сервера
 *
 * Что делает: описывает ответ `GET /v1/config` (SignedConfig) и его payload (ConfigPayload) — `protocol/openapi.yaml`.
 * Зачем: адреса серверов, TURN, флаги и пределы приходят одним подписанным документом (C-0010, ADR-017, ADR-030).
 * Связи: ConfigVerifier разбирает и проверяет; ServerDirectory хранит и отдаёт адрес; iOS — ClientConfig.swift.
 */

package chat.inly.messenger.services.config

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Ответ `GET /v1/config`.
 *
 * @property payload base64url байтов JSON [ConfigPayload].
 * @property signature base64url DER-подписи ECDSA P-256 / SHA-256 этих байтов.
 * @property keyId имя ключа подписи из [ConfigKeys].
 */
@Serializable
internal data class SignedConfig(
    val payload: String,
    val signature: String,
    @SerialName("key_id") val keyId: String,
)

/**
 * Проверенный конфиг.
 *
 * @property version ревизия списка серверов.
 * @property issuedAt когда подписан (unix-с); конфиг старше кэшированного не берётся.
 * @property expiresAt до какого момента валиден (unix-с).
 * @property minProto минимальная версия протокола сервера.
 * @property servers адреса серверов.
 * @property turn адреса своего TURN.
 * @property features флаги функций.
 * @property limits пределы.
 * @property mapTiles плитки карты (C-0118, ADR-106); `null` — OpenStreetMap.
 * @property desktop последняя версия десктопа (C-0027 Ф6); телефоны не читают.
 */
@Serializable
internal data class ConfigPayload(
    val version: Int,
    @SerialName("issued_at") val issuedAt: Long,
    @SerialName("expires_at") val expiresAt: Long,
    @SerialName("min_proto") val minProto: Int = 1,
    val servers: List<ConfigServer>,
    val turn: List<ConfigTurn> = emptyList(),
    val features: ConfigFeatures = ConfigFeatures(),
    val limits: ConfigLimits = ConfigLimits(),
    val desktop: ConfigDesktop? = null,
    @SerialName("map_tiles") val mapTiles: ConfigMapTiles? = null,
) {
    /** Адреса по порядку перебора: меньший `priority` раньше. */
    val orderedUrls: List<String> get() = servers.sortedBy { it.priority }.map { it.url.trimEnd('/') }
}

/**
 * Адрес сервера.
 *
 * @property url https-адрес без завершающего слэша.
 * @property region метка пути: `direct` или `eu` (через Cloudflare).
 * @property priority порядок перебора.
 */
@Serializable
internal data class ConfigServer(val url: String, val region: String = "", val priority: Int = 0)

/**
 * Адрес TURN.
 *
 * @property url `turns:` или `turn:` адрес.
 */
@Serializable
internal data class ConfigTurn(val url: String)

/**
 * Флаги функций.
 *
 * @property messages сообщения.
 * @property calls «Общение» и звонки.
 * @property video видеозвонки.
 * @property callkit входящий через VoIP-пуш (iOS).
 * @property attachments вложения.
 */
@Serializable
internal data class ConfigFeatures(
    val messages: Boolean = false,
    val calls: Boolean = false,
    val video: Boolean = false,
    val callkit: Boolean = false,
    val attachments: Boolean = false,
)

/**
 * Пределы.
 *
 * @property messageMaxChars длина сообщения.
 * @property attachmentMaxBytes файл вложения, байт.
 * @property callMaxMinutes длина звонка, минут.
 */
@Serializable
internal data class ConfigLimits(
    @SerialName("message_max_chars") val messageMaxChars: Int = DEFAULT_MESSAGE_MAX_CHARS,
    @SerialName("attachment_max_bytes") val attachmentMaxBytes: Long = DEFAULT_ATTACHMENT_MAX_BYTES,
    @SerialName("call_max_minutes") val callMaxMinutes: Int = DEFAULT_CALL_MAX_MINUTES,
) {
    /** Значения по умолчанию — как на сервере. */
    private companion object {
        /** Предел длины сообщения, как MESSAGE_MAX_CHARS сервера. */
        const val DEFAULT_MESSAGE_MAX_CHARS = 2000

        /** Предел файла вложения, как ATTACHMENT_MAX_MB сервера (25 МБ). */
        const val DEFAULT_ATTACHMENT_MAX_BYTES = 25L * 1024 * 1024

        /** Предел звонка, как CALL_MAX_MINUTES сервера. */
        const val DEFAULT_CALL_MAX_MINUTES = 240
    }
}

/**
 * Плитки карты (C-0118).
 *
 * @property url https-шаблон с {z}, {x} и {y}.
 * @property attribution подпись поставщика.
 */
@Serializable
internal data class ConfigMapTiles(val url: String, val attribution: String)

/**
 * Последняя версия десктопа (C-0027 Ф6).
 *
 * @property version версия вида 1.0.0.
 * @property macUrl https-адрес .dmg.
 * @property winUrl https-адрес .msi.
 */
@Serializable
internal data class ConfigDesktop(
    val version: String,
    @SerialName("mac_url") val macUrl: String,
    @SerialName("win_url") val winUrl: String,
)
