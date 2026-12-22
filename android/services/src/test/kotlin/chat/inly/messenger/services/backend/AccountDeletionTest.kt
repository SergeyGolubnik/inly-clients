/*
 * AccountDeletionTest.kt
 * Inly Android · Services · Удаление аккаунта
 *
 * Что делает: проверяет удаление с подтверждением прежнего id, отказ сервера и повторный запуск.
 * Зачем: удаление не должно регистрировать другой аккаунт, в том числе при потере ответа.
 * Связи: HttpBackendClient, DeviceIdentity, FakeBackendTransport.
 */

package chat.inly.messenger.services.backend

import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.services.backend.dto.AuthTokenRequest
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.testing.FakeDispatcherProvider
import chat.inly.messenger.services.testing.InMemorySecureStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED

/** Удаление со своим ключом и управляемым ответом сервера. */
class AccountDeletionTest {
    /** Хранилище тестового устройства. */
    private val store = InMemorySecureStore()

    /** Ключ сохраняется между перезапусками. */
    private val key = MemoryDeviceKey()

    /** Отказ входа старым ключом. */
    private val revoked = BackendResponse(HTTP_UNAUTHORIZED, """{"code":"device_revoked","error":"revoked"}""")

    /** Подтверждение удаления по контракту. */
    private val deleted = BackendResponse(HTTP_OK, ApiFixtures.read("delete.response"))

    /** Сеть тестового устройства. */
    private val transport = FakeBackendTransport { request ->
        if (FakeAuth.handles(request)) FakeAuth.reply(request, "fresh") else deleted
    }

    /** При отсутствии id не годится даже сохранённый токен. */
    @Test
    fun missingIdFailsWithoutNetwork() = runTest {
        store.set(StorageKeys.Secure.DEVICE_TOKEN, "stale")
        transport.handler = { error("no network without an id") }
        assertTrue(client().deleteDevice() is BackendResult.Failure)
        assertEquals("stale", store.get(StorageKeys.Secure.DEVICE_TOKEN))
        assertNull(store.get(StorageKeys.Secure.ACCOUNT_DELETION_REQUESTED))
    }

    /** Утрачен токен: подтверждаем прежний id подписью, после успеха нет фоновой регистрации. */
    @Test
    fun signsInAsOriginalDeviceAndStaysDeletedOnRestart() = runTest {
        store.set(StorageKeys.Secure.DEVICE_ID, FakeAuth.DEVICE_ID)
        assertEquals(BackendResult.Success(Unit), client().deleteDevice())
        // Авторизация отправлена с прежним идентификатором.
        val auth = BackendJson.format.decodeFromString(
            AuthTokenRequest.serializer(),
            transport.requests.first().body.orEmpty(),
        )
        assertEquals(FakeAuth.DEVICE_ID, auth.deviceId)
        assertEquals("fresh", transport.requests.last().bearer)
        assertNull(store.get(StorageKeys.Secure.DEVICE_TOKEN))
        assertNull(store.get(StorageKeys.Secure.DEVICE_ID))
        assertTrue(client().relayToken() is BackendResult.Failure)
        assertTrue(client().deleteDevice() is BackendResult.Failure)
        assertEquals(listOf(BackendEndpoint.AUTH_TOKEN, BackendEndpoint.DELETE), transport.paths())
    }

    /** При отзыве ключа не удаляем профиль, который мог бы появиться при повторной регистрации. */
    @Test
    fun revokedDeviceCannotRegisterOrDelete() = runTest {
        store.set(StorageKeys.Secure.DEVICE_ID, FakeAuth.DEVICE_ID)
        store.set(StorageKeys.Secure.DEVICE_TOKEN, "expired")
        transport.handler = { request ->
            if (request.url.endsWith(BackendEndpoint.AUTH_CHALLENGE)) FakeAuth.reply(request, "") else revoked
        }
        assertEquals(BackendErrorCode.DEVICE_REVOKED, client().deleteDevice().httpCode())
        assertEquals(listOf(BackendEndpoint.AUTH_TOKEN), transport.paths())
        assertEquals(FakeAuth.DEVICE_ID, store.get(StorageKeys.Secure.DEVICE_ID))
        assertEquals("expired", store.get(StorageKeys.Secure.DEVICE_TOKEN))
        assertEquals(BackendErrorCode.DEVICE_REVOKED, client().renewedToken("expired").httpCode())
        assertEquals(listOf(BackendEndpoint.AUTH_TOKEN, BackendEndpoint.AUTH_TOKEN), transport.paths())
    }

    /** До выдачи токена сеть может пропасть. На сервере удаление ещё не запрашивали. */
    @Test
    fun signInNetworkFailureKeepsOriginalSession() = runTest {
        store.set(StorageKeys.Secure.DEVICE_ID, FakeAuth.DEVICE_ID)
        store.set(StorageKeys.Secure.DEVICE_TOKEN, "current")
        transport.handler = { throw IOException() }
        assertEquals(BackendResult.Failure(BackendError.Network), client().deleteDevice())
        assertNull(store.get(StorageKeys.Secure.ACCOUNT_DELETION_REQUESTED))
        assertEquals(BackendResult.Success("current"), client().relayToken())
    }

    /** Отказ самого удаления не обрабатывается общим повтором через регистрацию. */
    @Test
    fun deleteUnauthorizedIsFinal() = runTest {
        store.set(StorageKeys.Secure.DEVICE_ID, FakeAuth.DEVICE_ID)
        transport.handler = { request ->
            if (FakeAuth.handles(request)) FakeAuth.reply(request, "fresh") else revoked
        }
        assertEquals(BackendErrorCode.DEVICE_REVOKED, client().deleteDevice().httpCode())
        assertEquals(listOf(BackendEndpoint.AUTH_TOKEN, BackendEndpoint.DELETE), transport.paths())
        assertEquals(FakeAuth.DEVICE_ID, store.get(StorageKeys.Secure.DEVICE_ID))
    }

    /** Успешный HTTP-статус без логического deleted=true оставляет реквизиты для проверки и повтора. */
    @Test
    fun invalidConfirmationDoesNotReportSuccess() = runTest {
        store.set(StorageKeys.Secure.DEVICE_ID, FakeAuth.DEVICE_ID)
        for (body in listOf("invalid", "{}", """{"deleted":false}""", """{"deleted":"true"}""")) {
            transport.handler = { request ->
                if (FakeAuth.handles(request)) FakeAuth.reply(request, "fresh") else BackendResponse(HTTP_OK, body)
            }
            assertEquals(BackendResult.Failure(BackendError.Malformed), client().deleteDevice())
            assertEquals(FakeAuth.DEVICE_ID, store.get(StorageKeys.Secure.DEVICE_ID))
        }
    }

    /** При обрыве после отправки сервер мог успеть удалить аккаунт. После перезапуска нельзя создать новый. */
    @Test
    fun lostResponseDoesNotAllowImplicitRegistration() = runTest {
        store.set(StorageKeys.Secure.DEVICE_ID, FakeAuth.DEVICE_ID)
        transport.handler = { request ->
            if (FakeAuth.handles(request)) FakeAuth.reply(request, "fresh") else throw IOException()
        }
        assertEquals(BackendResult.Failure(BackendError.Network), client().deleteDevice())
        transport.handler = { request ->
            if (request.url.endsWith(BackendEndpoint.AUTH_CHALLENGE)) FakeAuth.reply(request, "") else revoked
        }
        assertEquals(BackendErrorCode.DEVICE_REVOKED, client().relayToken().httpCode())
        assertEquals(
            listOf(BackendEndpoint.AUTH_TOKEN, BackendEndpoint.DELETE, BackendEndpoint.AUTH_TOKEN),
            transport.paths(),
        )
    }

    /** Фоновый вход и второй запрос удаления ждут результата первого удаления. */
    @Test
    fun concurrentRequestsCannotRecreateAccount() = runTest {
        store.set(StorageKeys.Secure.DEVICE_ID, FakeAuth.DEVICE_ID)
        // Между отправкой и ответом стартуют ещё два запроса.
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        transport.handler = { request ->
            if (FakeAuth.handles(request)) {
                FakeAuth.reply(request, "fresh")
            } else {
                started.complete(Unit)
                finish.await()
                deleted
            }
        }
        // Одна идентичность для всех запросов приложения.
        val client = client()
        val first = async { client.deleteDevice() }
        started.await()
        // Ещё одно удаление не должно вызвать регистрацию.
        val other = async { client.deleteDevice() }
        // Параллельное соединение с сервером.
        val background = async { client.relayToken() }
        finish.complete(Unit)
        assertEquals(BackendResult.Success(Unit), first.await())
        assertTrue(other.await() is BackendResult.Failure)
        assertTrue(background.await() is BackendResult.Failure)
        assertEquals(listOf(BackendEndpoint.AUTH_TOKEN, BackendEndpoint.DELETE), transport.paths())
    }

    /** Для привязанного компьютера после штатной отвязки доступен повторный вход. */
    @Test
    fun desktopCanRegisterAfterUnlink() = runTest {
        store.set(StorageKeys.Secure.DEVICE_ID, FakeAuth.DEVICE_ID)
        assertEquals(BackendResult.Success(Unit), client(platform = "macos").deleteDevice())
        assertNull(store.get(StorageKeys.Secure.ACCOUNT_DELETION_REQUESTED))
    }

    /** При восстановлении или переносе нельзя подставить другой аккаунт в сохранённую историю. */
    @Test
    fun cannotRecoverIntoDeletedProfile() = runTest {
        store.set(StorageKeys.Secure.DEVICE_ID, FakeAuth.DEVICE_ID)
        assertEquals(BackendResult.Success(Unit), client().deleteDevice())
        // Перезапуск приложения на прежнем устройстве.
        val identity = DeviceIdentity(store, key, FakeDispatcherProvider(StandardTestDispatcher(testScheduler)))
        assertTrue(identity.recover { error("unexpected recovery") } is BackendResult.Failure)
        assertNull(identity.deviceId())
        assertNull(identity.deviceToken())
    }

    /** Клиент с тем же хранилищем и ключом. */
    private fun TestScope.client(platform: String = BackendEndpoint.PLATFORM): HttpBackendClient {
        // Повторный запуск с тем же защищённым хранилищем.
        val identity = DeviceIdentity(store, key, FakeDispatcherProvider(StandardTestDispatcher(testScheduler)))
        return HttpBackendClient(transport, identity, { "https://example.test" }, platform = platform)
    }

    /** Код отказа сервера. */
    private fun BackendResult<*>.httpCode(): BackendErrorCode? =
        ((this as BackendResult.Failure).error as BackendError.Http).code
}
