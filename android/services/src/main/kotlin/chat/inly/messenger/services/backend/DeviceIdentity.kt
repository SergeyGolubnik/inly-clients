/*
 * DeviceIdentity.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: идентичность устройства для сервера Inly (C-0009): ключ устройства в Keystore, id устройства
 * и токен доступа (24 ч), выданные сервером; id и токен лежат в SecureStore.
 * Получение токена — одно на все параллельные запросы.
 * Зачем: UUID-как-пароль Совы можно было скопировать; закрытый ключ из Keystore не извлечь (ADR-013).
 * Связи: пользуется HttpBackendClient; хранилище — SecureStore; ключи — StorageKeys.Secure. Аналог на iOS —
 * DeviceIdentity.swift.
 */

package chat.inly.messenger.services.backend

import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.util.DispatcherProvider
import chat.inly.messenger.models.device.DeviceId
import chat.inly.messenger.services.storage.SecureStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.util.Base64

/**
 * Идентичность устройства.
 *
 * @property store секретное хранилище.
 * @property key ключ устройства.
 * @property dispatchers диспетчеры: хранилище и ключ — на диспетчере ввода-вывода.
 */
internal class DeviceIdentity(
    private val store: SecureStore,
    private val key: DeviceKey,
    private val dispatchers: DispatcherProvider,
) {
    /** Замок получения токена: параллельные запросы ждут идущий вход, а не входят сами. */
    private val registrationLock = Mutex()

    /** Id устройства, выданный сервером; `null` — устройство ещё не регистрировалось. */
    suspend fun deviceId(): DeviceId? = withContext(dispatchers.io) {
        store.get(StorageKeys.Secure.DEVICE_ID)?.takeIf { it.isNotEmpty() }?.let(::DeviceId)
    }

    /** Запоминает id устройства после регистрации; `null` — забыть (сервер устройство не знает). */
    suspend fun setDeviceId(id: String?) = withContext(dispatchers.io) { store.set(StorageKeys.Secure.DEVICE_ID, id) }

    /** Открытый ключ устройства, base64url без `=`. */
    suspend fun publicKey(): String = withContext(dispatchers.io) { b64(key.publicKey()) }

    /** Токен доступа, выданный сервером; `null` — его ещё нет. */
    suspend fun deviceToken(): String? = withContext(dispatchers.io) {
        store.get(StorageKeys.Secure.DEVICE_TOKEN)?.takeIf { it.isNotEmpty() }
    }

    /**
     * Токен: сохранённый или полученный входом «один на всех». Если вход уже идёт, вызов ждёт его
     * и получает тот же токен.
     *
     * @param register вход на сервере. После запроса удаления разрешён только вход в прежний аккаунт.
     */
    suspend fun tokenOrRegister(register: suspend (String?) -> BackendResult<String>): BackendResult<String> =
        registrationLock.withLock {
            // Если ответ удаления потерялся, старый id ещё можно проверить, но нельзя подменять его новым.
            val requiredId = if (deletionRequested()) deviceId()?.value ?: return@withLock noAccount() else null
            // Токен мог появиться, пока вызов ждал замок.
            val existing = deviceToken()
            if (existing != null) return@withLock BackendResult.Success(existing)
            // Итог входа; удачный — сохраняется.
            val result = register(requiredId)
            if (result is BackendResult.Success) {
                withContext(dispatchers.io) { store.set(StorageKeys.Secure.DEVICE_TOKEN, result.value) }
            }
            result
        }

    /**
     * Удаляем только исходный аккаунт. Захватить тот же замок, что при регистрации и переносе, до ответа сервера.
     * На телефоне запомнить запрет регистрации до отправки, в том числе на случай потери ответа или перезапуска.
     * У связанного компьютера свой сценарий отвязки с локальной очисткой и повторным показом QR.
     */
    suspend fun deleteCurrent(
        primary: Boolean,
        signIn: suspend (String) -> BackendResult<String>,
        send: suspend (String) -> BackendResult<Unit>,
    ): BackendResult<Unit> {
        // Пока ждём завершения другого входа, профиль мог поменяться.
        val target = deviceId() ?: return noAccount()
        return registrationLock.withLock {
            if (deviceId() != target) return@withLock noAccount()
            // Сбой до отправки удаления не мешает дальнейшей работе с текущим аккаунтом.
            when (val auth = signIn(target.value)) {
                is BackendResult.Failure -> {
                    if (primary && (auth.error as? BackendError.Http)?.code == BackendErrorCode.DEVICE_REVOKED) {
                        rememberDeletion()
                    }
                    auth
                }
                is BackendResult.Success -> deleteAuthorized(primary, auth.value, send)
            }
        }
    }

    /** После выдачи токена защитить локальные данные до отправки запроса. */
    private suspend fun deleteAuthorized(
        primary: Boolean,
        token: String,
        send: suspend (String) -> BackendResult<Unit>,
    ): BackendResult<Unit> {
        if (token.isBlank() || (primary && !rememberDeletion())) return BackendResult.Failure(BackendError.Malformed)
        // Только подтверждённое удаление снимает локальные реквизиты входа.
        val result = send(token)
        if (primary && result is BackendResult.Success) {
            withContext(NonCancellable + dispatchers.io) {
                store.set(StorageKeys.Secure.DEVICE_TOKEN, null)
                store.set(StorageKeys.Secure.DEVICE_ID, null)
            }
        }
        return result
    }

    /** Запретить фоновое создание нового аккаунта с прежними ключами и очередью сообщений. */
    private suspend fun rememberDeletion(): Boolean = withContext(dispatchers.io) {
        store.set(StorageKeys.Secure.ACCOUNT_DELETION_REQUESTED, "true")
        store.contains(StorageKeys.Secure.ACCOUNT_DELETION_REQUESTED)
    }

    /** Действует до полной очистки приложения. */
    private suspend fun deletionRequested(): Boolean = withContext(dispatchers.io) {
        store.contains(StorageKeys.Secure.ACCOUNT_DELETION_REQUESTED)
    }

    /** Нет идентификатора для входа в исходный аккаунт. */
    private fun noAccount(): BackendResult.Failure =
        BackendResult.Failure(BackendError.Http(HttpURLConnection.HTTP_UNAUTHORIZED, BackendErrorCode.UNAUTHORIZED, ""))

    /**
     * Сбрасывает токен, только если он всё ещё [ifEqual] (его отверг сервер): новый токен, который параллельный
     * запрос уже получил, не теряется (ERR-0033 iOS).
     */
    suspend fun clearToken(ifEqual: String) {
        registrationLock.withLock {
            withContext(dispatchers.io) {
                if (store.get(StorageKeys.Secure.DEVICE_TOKEN) == ifEqual) {
                    store.set(StorageKeys.Secure.DEVICE_TOKEN, null)
                }
            }
        }
    }

    /** Подпись произвольной строки входа (восстановление по фразе: `inly-recover-v1\n…`), base64url без `=`. */
    suspend fun signText(text: String): String = withContext(dispatchers.io) { b64(key.sign(text.toByteArray())) }

    /**
     * Восстановление по фразе (C-0050): под замком входа (параллельный запрос не зарегистрирует новый ключ отдельной
     * учётной записью) прежние id и токен забываются, ключ устройства заменяется новым, [send] отправляет
     * восстановление с этим ключом; удачный итог — пара (id телефона, токен) — сохраняется.
     */
    suspend fun recover(send: suspend () -> BackendResult<Pair<String, String>>): BackendResult<Unit> =
        registrationLock.withLock {
            if (deletionRequested()) return@withLock noAccount()
            withContext(dispatchers.io) {
                store.set(StorageKeys.Secure.DEVICE_TOKEN, null)
                store.set(StorageKeys.Secure.DEVICE_ID, null)
                key.rotate()
            }
            send().map { (deviceId, token) ->
                withContext(dispatchers.io) {
                    store.set(StorageKeys.Secure.DEVICE_ID, deviceId)
                    store.set(StorageKeys.Secure.DEVICE_TOKEN, token)
                }
            }
        }

    /** Забыть устройство (отвязка десктопа, C-0040): следующий запрос зарегистрирует ключ заново новым устройством. */
    suspend fun forget() {
        registrationLock.withLock {
            withContext(dispatchers.io) {
                store.set(StorageKeys.Secure.DEVICE_TOKEN, null)
                store.set(StorageKeys.Secure.DEVICE_ID, null)
            }
        }
    }

    /** base64url без `=`. */
    private fun b64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}

/** Подпись строки входа по ключу устройства. */
internal suspend fun DeviceIdentity.sign(challenge: String, subject: String): String =
    signText("inly-auth-v1\n$challenge\n$subject")
