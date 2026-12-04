/*
 * HttpRecoveryService.kt
 * Inly Android · Services · Резервная фраза
 *
 * Что делает: резервная фраза поверх сервера Inly (C-0050, protocol/recovery.md): состояние, включение, выключение и
 * восстановление учётной записи на этом телефоне новым ключом устройства.
 * Зачем: ключи и подписи — только здесь; экраны работают с RecoveryService.
 * Связи: запросы — AuthorizedGateway и HttpBackendClient.anonymousPost; ключ, id и токен — DeviceIdentity; ключи —
 * RecoveryPhrase; тела — RecoveryDto. Создаёт ServicesGraph.
 */

package chat.inly.messenger.services.recovery

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.DeviceIdentity
import chat.inly.messenger.services.backend.dto.AuthChallengeResponse
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.map
import chat.inly.messenger.services.backup.BackupKeyStore
import chat.inly.messenger.services.communication.call
import kotlinx.serialization.DeserializationStrategy

/**
 * Резервная фраза поверх сервера Inly.
 *
 * @property gateway запросы с токеном устройства.
 * @property anonymousPost `POST` маршрутов входа без токена.
 * @property identity ключ, id и токен устройства.
 * @property afterRecovery учётная запись восстановлена: выложить ключи E2E, профиль пушей, обновить контакты.
 * @property platform платформа телефона в запросе восстановления.
 * @property backupKeys ключ копии переписки: обёртка ключом фразы (C-0065, ADR-070); `null` — без копии.
 * @property afterEnable новая фраза включена: копия в папке получает новую обёртку ключа.
 */
internal class HttpRecoveryService(
    private val gateway: AuthorizedGateway,
    private val anonymousPost: suspend (String, String) -> BackendResult<String>,
    private val identity: DeviceIdentity,
    private val afterRecovery: suspend () -> Unit = {},
    private val platform: String = BackendEndpoint.PLATFORM,
    private val backupKeys: BackupKeyStore? = null,
    private val afterEnable: suspend () -> Unit = {},
) : RecoveryService {
    /** Состояние фразы на сервере. */
    override suspend fun status(): BackendResult<RecoveryStatus> =
        gateway.call(GET, BackendEndpoint.ACCOUNT_RECOVERY, null, RecoveryStatus.serializer())

    /** Включить фразу: на сервер — только поиск и хэш секрета. */
    override suspend fun enable(words: List<String>): BackendResult<Unit> {
        // Верная фраза; неверную на сервер не шлём.
        val valid = RecoveryPhrase.check(words) as? PhraseCheck.Valid
            ?: return BackendResult.Failure(BackendError.Malformed)
        // Ключи фразы.
        val keys = RecoveryPhrase.keys(valid.entropy)
        // Тело запроса: только поиск и хэш секрета, сама фраза на сервер не уходит.
        val body = BackendJson.format.encodeToString(
            RecoverySetRequest.serializer(),
            RecoverySetRequest(keys.recoveryId, keys.verifier),
        )
        val result = gateway.send(PUT, BackendEndpoint.ACCOUNT_RECOVERY, body, binary = false).map { }
        // Копия переписки открывается этой фразой: MBK оборачивается её ключом сейчас, пока энтропия в памяти.
        if (result is BackendResult.Success) {
            backupKeys?.wrapWithPhrase(RecoveryPhrase.backupKey(valid.entropy))
            afterEnable()
        }
        return result
    }

    /** Выключить фразу. */
    override suspend fun disable(): BackendResult<Unit> =
        gateway.send(DELETE, BackendEndpoint.ACCOUNT_RECOVERY, null, binary = false).map { }
            .also { if (it is BackendResult.Success) backupKeys?.dropPhraseWrap() }

    /** Восстановление: сменить ключ, отправить, сохранить id и токен. */
    override suspend fun recover(phrase: PhraseCheck.Valid): BackendResult<Unit> {
        // Ключи фразы.
        val keys = RecoveryPhrase.keys(phrase.entropy)
        // Учётную запись, которую телефон уже завёл, НЕ удаляем: на iPhone ключ переживает переустановку, и это может
        // быть та самая, что восстанавливается (ERR-0087). Пустая просто остаётся со старым ключом.
        // Итог восстановления под замком входа.
        val result = identity.recover { send(keys) }
        if (result is BackendResult.Success) {
            AppLog.note("учётная запись восстановлена по фразе")
            // Ключ фразы для копии переписки — в память, до открытия копии (C-0065).
            backupKeys?.rememberRecovered(RecoveryPhrase.backupKey(phrase.entropy))
            afterRecovery()
        } else {
            AppLog.note("восстановление по фразе не удалось (${(result as BackendResult.Failure).error})")
        }
        return result
    }

    /** challenge → подпись новым ключом → `POST /v1/auth/recover`; итог — (id телефона, токен). */
    private suspend fun send(keys: RecoveryKeys): BackendResult<Pair<String, String>> {
        // Одноразовый challenge сервера.
        val challenge = when (val c = anonymousPost(BackendEndpoint.AUTH_CHALLENGE, "{}")) {
            is BackendResult.Failure -> return c
            is BackendResult.Success -> decode(AuthChallengeResponse.serializer(), c.value)?.challenge
                ?: return BackendResult.Failure(BackendError.Malformed)
        }
        // Новый ключ устройства.
        val publicKey = identity.publicKey()
        // Тело восстановления.
        val request = AuthRecoverRequest(
            recoveryId = keys.recoveryId,
            recoveryAuth = keys.recoveryAuth,
            publicKey = publicKey,
            challenge = challenge,
            signature = identity.signText("inly-recover-v1\n$challenge\n$publicKey\n${keys.recoveryId}"),
            platform = platform,
        )
        // Тело текстом.
        val body = BackendJson.format.encodeToString(AuthRecoverRequest.serializer(), request)
        return when (val sent = anonymousPost(BackendEndpoint.AUTH_RECOVER, body)) {
            is BackendResult.Failure -> sent
            is BackendResult.Success -> decode(AuthRecoverResponse.serializer(), sent.value)
                ?.let { BackendResult.Success(it.deviceId to it.token) }
                ?: BackendResult.Failure(BackendError.Malformed)
        }
    }

    /** JSON → [strategy]; ошибка разбора — `null`. */
    private fun <T> decode(strategy: DeserializationStrategy<T>, text: String): T? =
        runCatching { BackendJson.format.decodeFromString(strategy, text) }.getOrNull()

    /** Методы HTTP. */
    private companion object {
        /** Чтение. */
        const val GET = "GET"

        /** Запись. */
        const val PUT = "PUT"

        /** Удаление. */
        const val DELETE = "DELETE"
    }
}
