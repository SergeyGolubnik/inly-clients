/*
 * DeviceKey.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: ключ устройства ECDSA P-256 для входа на сервер (C-0009, ADR-013): открытый ключ (SPKI DER) и подпись
 * строки входа (SHA-256, DER). Закрытый ключ создаётся в Android Keystore и телефон не покидает.
 * Зачем: интерфейс — чтобы тесты подписывали ключом в памяти, а приложение — ключом из Keystore.
 * Связи: подписывает вход DeviceIdentity / HttpBackendClient; в тестах — ключ из java.security.
 * Аналог на iOS — DeviceKey.swift.
 */

package chat.inly.messenger.services.backend

/** Ключ устройства. */
internal interface DeviceKey {
    /** Открытый ключ: SPKI DER. */
    fun publicKey(): ByteArray

    /** Подпись ECDSA P-256 SHA-256 (DER) над [data]. */
    fun sign(data: ByteArray): ByteArray

    /** Закрытый ключ для ECDH (метки от телефона, C-0040); `null` — ключ в Keystore и не нужен (телефон). */
    fun agreementKey(): java.security.PrivateKey? = null

    /** Новый ключ вместо прежнего (восстановление по фразе, C-0050); по умолчанию менять нечего. */
    fun rotate() = Unit
}
