/*
 * TransferQr.kt
 * Inly Android · Services · Перенос на новый телефон
 *
 * Что делает: QR переноса по QR (C-0065, ADR-070, protocol/history-transfer.md § А):
 * `inly://transfer?v=1&k=<ключ устройства>&n=<nonce>&e=<ключ шифрования>` — собрать и разобрать.
 * Зачем: новый телефон показывает, старый сканирует; формат один на Android и iOS.
 * Связи: HttpTransferService; тест — TransferQrTest. Аналог на iOS — TransferQr.swift.
 */

package chat.inly.messenger.services.transfer

import java.util.Base64

/**
 * Содержимое QR переноса.
 *
 * @property publicKey ключ устройства нового телефона, P-256 SPKI DER, base64url.
 * @property nonce 16 случайных байт, base64url.
 * @property agreementKey одноразовый ключ шифрования пакета, P-256 SPKI DER, base64url.
 */
public data class TransferQr(val publicKey: String, val nonce: String, val agreementKey: String) {
    /** Строка для QR. */
    public fun uri(): String = "$PREFIX?v=1&k=$publicKey&n=$nonce&e=$agreementKey"

    /** Разбор и константы QR. */
    public companion object {
        private const val PREFIX = "inly://transfer"
        private const val NONCE_BYTES = 16
        private const val MAX_KEY_CHARS = 200

        /** Разбор строки из QR; не QR переноса или поля испорчены — `null`. */
        public fun parse(text: String): TransferQr? {
            // Поля строки после `?`; чужая схема — пусто.
            val fields = text.trim().takeIf { it.startsWith("$PREFIX?") }?.removePrefix("$PREFIX?")
                ?.split('&')
                ?.mapNotNull { pair ->
                    val at = pair.indexOf('=')
                    if (at <= 0) null else pair.substring(0, at) to pair.substring(at + 1)
                }
                ?.toMap()
                .orEmpty()
            // Ключ устройства, ключ шифрования и nonce — только при версии 1.
            val key = fields["k"]?.takeIf(::isKey)
            val agreement = fields["e"]?.takeIf(::isKey)
            val nonce = fields["n"]?.takeIf { bytes(it)?.size == NONCE_BYTES }
            return if (fields["v"] == "1" && key != null && agreement != null) {
                nonce?.let { TransferQr(key, it, agreement) }
            } else {
                null
            }
        }

        private fun isKey(value: String): Boolean =
            value.length <= MAX_KEY_CHARS && (bytes(value)?.isNotEmpty() == true)

        private fun bytes(value: String): ByteArray? =
            if (value.all { it.isLetterOrDigit() || it == '-' || it == '_' }) {
                runCatching { Base64.getUrlDecoder().decode(value) }.getOrNull()
            } else {
                null
            }
    }
}
