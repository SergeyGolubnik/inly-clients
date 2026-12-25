/*
 * AutoRestore.kt
 * Inly Android · Services · Автоматический возврат
 *
 * Что делает: держит у учётной записи ключ автоматического возврата (создаёт, обновляет имя, заменяет после возврата
 * или переноса) и возвращает аккаунт по найденному ключу.
 * Зачем: 12 слов никто не помнит; на новом телефоне достаточно одного нажатия (C-0125, ADR-114).
 * Связи: AutoKeyVault, RecoveryService, BackupKeyStore; protocol/recovery.md § «Автоматический возврат». Аналог iOS:
 * AutoRestore.swift.
 */

package chat.inly.messenger.services.recovery

import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backup.BackupKeyStore
import chat.inly.messenger.services.storage.SecureStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.SecureRandom

/** Автоматический возврат для экранов. */
public interface AutoRestoring {
    /** Аккаунты, которые можно вернуть на этом телефоне, новые первыми. */
    public suspend fun found(): List<AutoKey>

    /** Вернуть аккаунт [key]; прежний телефон выйдет из него. */
    public suspend fun recover(key: AutoKey): BackendResult<Unit>
}

/**
 * Ключ автоматического возврата этого телефона.
 *
 * @property gateway запросы с токеном устройства.
 * @property recovery вход по секрету — тот же, что по фразе.
 * @property vault хранилище с облачной копией.
 * @property store отметки телефона: чей ключ и согласован ли он с сервером.
 * @property backupKeys копия переписки открывается и этим ключом.
 * @property deviceId учётная запись телефона; `null` — ещё нет.
 * @property name имя владельца для показа на новом телефоне.
 * @property clock время, мс.
 */
public class AutoRestore internal constructor(
    private val gateway: AuthorizedGateway,
    private val recovery: () -> RecoveryService,
    private val vault: AutoKeyVault,
    private val store: SecureStore,
    private val backupKeys: BackupKeyStore,
    private val deviceId: suspend () -> String?,
    private val name: () -> String,
    private val clock: () -> Long = System::currentTimeMillis,
) : AutoRestoring {
    /** Один проход за раз: запуск и конец возврата зовут [ensure] почти вместе. */
    private val lock = Mutex()

    override suspend fun found(): List<AutoKey> = vault.list().orEmpty()

    override suspend fun recover(key: AutoKey): BackendResult<Unit> =
        recovery().recover(PhraseCheck.Valid(key.entropy)).also {
            // Использованный ключ сотрётся, когда его заменит новый.
            if (it is BackendResult.Success) store.set(StorageKeys.Secure.AUTO_RECOVERY_ID, key.id)
        }

    /** У учётной записи есть свой ключ в хранилище и на сервере; лишнего запроса, если всё уже так, нет. */
    public suspend fun ensure(): Unit = lock.withLock {
        val owner = deviceId() ?: return@withLock
        val keys = vault.list() ?: return@withLock
        val mine = keys.firstOrNull { it.id == store.get(StorageKeys.Secure.AUTO_RECOVERY_ID) }
        val settled = store.get(StorageKeys.Secure.AUTO_RECOVERY_OWNER) == owner
        when {
            settled && mine != null -> rename(mine)
            vault.available() -> create(owner, pending(keys))
            !settled -> drop(owner)
        }
    }

    /** Аккаунт удалён или ушёл на другой телефон: ключ больше никуда не ведёт. */
    internal suspend fun forget(): Unit = lock.withLock {
        OWN_KEYS.forEach { own -> store.get(own)?.let { vault.remove(it) } }
        store.set(StorageKeys.Secure.AUTO_RECOVERY_PENDING, null)
        store.set(StorageKeys.Secure.AUTO_RECOVERY_ID, null)
        store.set(StorageKeys.Secure.AUTO_RECOVERY_OWNER, null)
        backupKeys.setAutoKey(null)
    }

    /** Имя сменили — новый телефон покажет актуальное. */
    private suspend fun rename(key: AutoKey) {
        if (key.name != name()) vault.save(AutoKey(key.entropy, name(), key.savedAt))
    }

    /** Ключ, который прошлый запуск не успел согласовать с сервером. */
    private fun pending(keys: List<AutoKey>): AutoKey? =
        keys.firstOrNull { it.id == store.get(StorageKeys.Secure.AUTO_RECOVERY_PENDING) }

    /** Новый ключ: сначала хранилище, потом сервер; прежний стирается последним. */
    private suspend fun create(owner: String, pending: AutoKey?) {
        val key = pending
            ?: AutoKey(ByteArray(SECRET_BYTES).also(SecureRandom()::nextBytes), name(), clock() / MILLIS)
        store.set(StorageKeys.Secure.AUTO_RECOVERY_PENDING, key.id)
        if (pending == null && !vault.save(key)) return
        val keys = RecoveryPhrase.keys(key.entropy)
        val body = BackendJson.format.encodeToString(
            RecoverySetRequest.serializer(),
            RecoverySetRequest(keys.recoveryId, keys.verifier),
        )
        val sent = gateway.send(PUT, BackendEndpoint.ACCOUNT_RECOVERY_AUTO, body, binary = false)
        // Ответ мог потеряться уже после записи на сервере: ключ остаётся и уйдёт ещё раз при следующем запуске.
        if (sent !is BackendResult.Success) return
        val previous = store.get(StorageKeys.Secure.AUTO_RECOVERY_ID)
        store.set(StorageKeys.Secure.AUTO_RECOVERY_ID, key.id)
        store.set(StorageKeys.Secure.AUTO_RECOVERY_OWNER, owner)
        store.set(StorageKeys.Secure.AUTO_RECOVERY_PENDING, null)
        backupKeys.setAutoKey(RecoveryPhrase.backupKey(key.entropy))
        previous?.let { vault.remove(it) }
        AppLog.note("авто-ключ: сохранён")
    }

    /** Хранить ключ негде: ключ прежнего телефона тоже больше не должен работать. */
    private suspend fun drop(owner: String) {
        val sent = gateway.send(DELETE, BackendEndpoint.ACCOUNT_RECOVERY_AUTO, null, binary = false)
        if (sent is BackendResult.Success) store.set(StorageKeys.Secure.AUTO_RECOVERY_OWNER, owner)
    }

    private companion object {
        const val PUT = "PUT"
        const val DELETE = "DELETE"
        const val SECRET_BYTES = 16
        const val MILLIS = 1000L

        /** Отметки, под которыми записаны ключи этого телефона. */
        val OWN_KEYS = listOf(StorageKeys.Secure.AUTO_RECOVERY_ID, StorageKeys.Secure.AUTO_RECOVERY_PENDING)
    }
}
