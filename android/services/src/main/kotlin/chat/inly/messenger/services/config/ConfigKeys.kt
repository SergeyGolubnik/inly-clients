/*
 * ConfigKeys.kt
 * Inly Android · Services · Конфиг сервера
 *
 * Что делает: хранит открытые ключи подписи `GET /v1/config` (C-0010), зашитые в приложение.
 * Зачем: конфиг с адресами серверов принимается, только если подписан ключом отсюда, — подменить адреса по дороге
 * (DNS, прокси) нельзя. Два слота: текущий и запасной (смена ключа без потери старых сборок).
 * Связи: ConfigVerifier; `protocol/config-keys/README.md` (откуда ключ и как его сменить); на iOS — ConfigKeys.swift.
 */

package chat.inly.messenger.services.config

/** Зашитые открытые ключи подписи конфига. */
internal object ConfigKeys {
    /** Текущий ключ: base64 DER SubjectPublicKeyInfo (`protocol/config-keys/cfg-2026-1.pub`). */
    private const val CURRENT_ID = "cfg-2026-1"

    /** Открытый ключ текущего слота. */
    private const val CURRENT_KEY =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEAXN6fWTNN2sKtit5tjyy0utRAybp" +
            "vJH8/KiuhDUGQbNesXrwUTRZIxSmlFpF4kOQrzY7OTVIr7JXh1+9bKwlBg=="

    /** Запасной слот: пусто, пока запасной ключ не выпущен (`protocol/config-keys/README.md`). */
    private const val SPARE_ID = ""

    /** Открытый ключ запасного слота. */
    private const val SPARE_KEY = ""

    /** Ключи по `key_id`; пустой слот не входит. */
    val pinned: Map<String, String> = buildMap {
        put(CURRENT_ID, CURRENT_KEY)
        if (SPARE_ID.isNotEmpty() && SPARE_KEY.isNotEmpty()) put(SPARE_ID, SPARE_KEY)
    }
}
