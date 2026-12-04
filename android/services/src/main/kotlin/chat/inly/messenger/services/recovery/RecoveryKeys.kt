/*
 * RecoveryKeys.kt
 * Inly Android · Services · Резервная фраза
 *
 * Что делает: ключи резервной фразы для сервера (protocol/recovery.md): поиск, секрет и его хэш.
 * Зачем: сервер получает только recovery_id и verifier, секрет — лишь при восстановлении.
 * Связи: выводит RecoveryPhrase.keys; шлёт HttpRecoveryService.
 */

package chat.inly.messenger.services.recovery

/**
 * Ключи фразы, base64url без `=`.
 *
 * @property recoveryId HKDF(E, "id", 16) — по нему сервер находит учётную запись.
 * @property recoveryAuth HKDF(E, "auth", 32) — секрет восстановления.
 * @property verifier SHA-256(recoveryAuth) — хранит сервер.
 */
internal class RecoveryKeys(val recoveryId: String, val recoveryAuth: String, val verifier: String)
