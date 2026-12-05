/*
 * HttpTransferServiceTest.kt
 * Inly Android · Services · Перенос на новый телефон · тесты
 *
 * Что проверяет: перенос по QR целиком на фейковом сервере (protocol/history-transfer.md § А): новый телефон
 * показывает QR с новым ключом, старый регистрирует заявку, грузит пакет `kind: transfer` на одноразовый ключ из QR
 * и передаёт учётную запись; новый подписывает claim (`inly-transfer-v1`), сохраняет id и токен, импортирует
 * переписку. Плюс: чужой QR — Malformed; отменённый перенос — transfer_invalid без сохранения id; QR из строки.
 * Связи: HttpTransferService, HistoryTransferService, DeviceIdentity, FakeBackendTransport.
 */

package chat.inly.messenger.services.transfer

import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendRequest
import chat.inly.messenger.services.backend.BackendResponse
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.DeviceIdentity
import chat.inly.messenger.services.backend.FakeBackendTransport
import chat.inly.messenger.services.backend.HttpBackendClient
import chat.inly.messenger.services.backend.MemoryDeviceKey
import chat.inly.messenger.services.devices.HistoryTransferService
import chat.inly.messenger.services.messages.MessagesSession
import chat.inly.messenger.services.messages.MessagesState
import chat.inly.messenger.services.testing.FakeDispatcherProvider
import chat.inly.messenger.services.testing.InMemorySecureStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** Перенос по QR на фейковом сервере. */
class HttpTransferServiceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = FakeTransferServer()

    /** Старый → новый: та же учётная запись, ключ новый, подпись claim верна, переписка на новом. */
    @Test
    fun fullTransfer() = runTest {
        val oldPhone = phone(id = PHONE_ID, token = "old-token", chats = mapOf("c1" to listOf(message("m1", "привет"))))
        val newPhone = phone(id = "fresh-id", token = "fresh-token")
        val oldKeyOfNew = newPhone.key.publicKey()
        var sendResult: BackendResult<Unit>? = null
        val stages = mutableListOf<TransferStage>()
        val received = newPhone.service.receive(
            onQr = { qr -> launch { sendResult = oldPhone.service.send(qr) {} } },
            onStage = { stages += it },
        )
        assertEquals(BackendResult.Success(Unit), sendResult)
        assertEquals(BackendResult.Success(TransferReceived(historyImported = true)), received)
        // Новый ключ, им подписан claim; id и токен — перенесённой учётной записи.
        assertEquals(1, newPhone.key.rotations)
        assertTrue(!oldKeyOfNew.contentEquals(newPhone.key.publicKey()))
        val claim = server.claim ?: error("claim не пришёл")
        val publicKey = claim["public_key"]!!.jsonPrimitive.content
        val nonce = claim["nonce"]!!.jsonPrimitive.content
        assertEquals(b64(newPhone.key.publicKey()), publicKey)
        val signature = claim["signature"]!!.jsonPrimitive.content
        assertTrue(verify(publicKey, "inly-transfer-v1\nc-1\n$publicKey\n$nonce", signature))
        assertEquals(publicKey, server.registeredKey)
        assertEquals(PHONE_ID, newPhone.store.values[StorageKeys.Secure.DEVICE_ID])
        assertEquals("claimed-token", newPhone.store.values[StorageKeys.Secure.DEVICE_TOKEN])
        // Переписка дошла, пакет стёрт, этапы по порядку.
        assertEquals(listOf("привет"), newPhone.session.imported["c1"]?.map { it.text })
        assertTrue(server.deleted)
        assertEquals(
            listOf(
                TransferStage.WAITING_SCAN,
                TransferStage.SENDING,
                TransferStage.HANDOVER,
                TransferStage.IMPORTING,
                TransferStage.DONE,
            ),
            stages,
        )
    }

    /** Пакета нет (F23 С3): учётная запись на новом телефоне, переписки нет — итог всё равно успешный. */
    @Test
    fun receiveWithoutPackageStillSignsIn() = runTest {
        // Сервер отдаёт пакет старого телефона, но список переноса пуст — пакет не скачался.
        server.emptyTransfer = true
        val oldPhone = phone(id = PHONE_ID, token = "old-token", chats = mapOf("c1" to listOf(message("m1", "привет"))))
        val newPhone = phone(id = "fresh-id", token = "fresh-token")
        var sendResult: BackendResult<Unit>? = null
        val received = newPhone.service.receive(
            onQr = { qr -> launch { sendResult = oldPhone.service.send(qr) {} } },
            onStage = {},
        )
        assertEquals(BackendResult.Success(Unit), sendResult)
        assertEquals(BackendResult.Success(TransferReceived(historyImported = false)), received)
        // Учётная запись перешла: id и токен сохранены, переписки нет.
        assertEquals(PHONE_ID, newPhone.store.values[StorageKeys.Secure.DEVICE_ID])
        assertEquals("claimed-token", newPhone.store.values[StorageKeys.Secure.DEVICE_TOKEN])
        assertTrue(newPhone.session.imported.isEmpty())
        assertTrue(newPhone.session.state.value.chats.isEmpty())
    }

    /** Не QR переноса — Malformed, на сервер ничего не ушло. */
    @Test
    fun foreignQrRefused() = runTest {
        val oldPhone = phone(id = PHONE_ID, token = "old-token")
        val result = oldPhone.service.send("https://inly.chat/c/ABCD") {}
        assertEquals(BackendResult.Failure(BackendError.Malformed), result)
        assertTrue(oldPhone.transport.requests.isEmpty())
    }

    /** Перенос отменён на старом: новый получает transfer_invalid, id не сохраняется. */
    @Test
    fun cancelledTransfer() = runTest {
        server.cancelled = true
        val newPhone = phone(id = "fresh-id", token = "fresh-token")
        val result = newPhone.service.receive(onQr = {}, onStage = {})
        val error = (result as BackendResult.Failure).error as BackendError.Http
        assertEquals(BackendErrorCode.TRANSFER_INVALID, error.code)
        assertNull(newPhone.store.values[StorageKeys.Secure.DEVICE_ID])
    }

    /** QR собирается и разбирается; испорченные поля — null. */
    @Test
    fun qrRoundTrip() {
        val nonce = b64(ByteArray(16) { it.toByte() })
        val qr = TransferQr("AAAA", nonce, "BBBB")
        assertEquals(qr, TransferQr.parse(qr.uri()))
        assertNull(TransferQr.parse("inly://transfer?v=2&k=AAAA&n=$nonce&e=BBBB"))
        assertNull(TransferQr.parse("inly://transfer?v=1&k=AAAA&n=short&e=BBBB"))
        assertNull(TransferQr.parse("inly://transfer?v=1&k=AA+A&n=$nonce&e=BBBB"))
    }

    /** Телефон теста: хранилище, ключ, клиент, сервис переноса. */
    private inner class Phone(
        val store: InMemorySecureStore,
        val key: MemoryDeviceKey,
        val transport: FakeBackendTransport,
        val session: FakeSession,
        val service: HttpTransferService,
    )

    private fun TestScope.phone(id: String, token: String, chats: Map<String, List<ChatMessage>> = emptyMap()): Phone {
        val store = InMemorySecureStore()
        store.set(StorageKeys.Secure.DEVICE_ID, id)
        store.set(StorageKeys.Secure.DEVICE_TOKEN, token)
        val key = MemoryDeviceKey()
        val transport = FakeBackendTransport { request -> server.reply(request) }
        val identity = DeviceIdentity(store, key, FakeDispatcherProvider(StandardTestDispatcher(testScheduler)))
        val client = HttpBackendClient(transport = transport, identity = identity, baseUrl = { "https://example.test" })
        val session = FakeSession(chats)
        val history = HistoryTransferService(client.gateway, { session }, folder.newFolder())
        val service = HttpTransferService(
            gateway = client.gateway,
            anonymousPost = client.anonymousPost,
            anonymousGet = client.anonymousGet,
            identity = identity,
            history = history,
            pause = { kotlinx.coroutines.delay(it) },
            clock = { 0L },
        )
        return Phone(store, key, transport, session, service)
    }

    private fun message(id: String, text: String) =
        ChatMessage(id = id, clientId = null, contactId = "c1", outgoing = false, text = text, createdAt = 10)

    private fun verify(publicKey: String, text: String, signature: String): Boolean {
        val spec = X509EncodedKeySpec(Base64.getUrlDecoder().decode(publicKey))
        val pub = KeyFactory.getInstance("EC").generatePublic(spec)
        return Signature.getInstance("SHA256withECDSA").run {
            initVerify(pub)
            update(text.toByteArray())
            verify(Base64.getUrlDecoder().decode(signature))
        }
    }

    private fun b64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    /** Переписка телефона теста: отдаёт [chats], запоминает импорт. */
    internal class FakeSession(chats: Map<String, List<ChatMessage>>) : MessagesSession {
        override val state: StateFlow<MessagesState> = MutableStateFlow(MessagesState(chats = chats))
        val imported = mutableMapOf<String, List<ChatMessage>>()
        override fun activate() = Unit
        override fun deactivate() = Unit
        override suspend fun sync() = Unit
        override fun openChat(contactId: String?) = Unit
        override fun userTyped(contactId: String) = Unit
        override fun clearChat(contactId: String) = Unit
        override fun keepOnly(contactIds: Set<String>) = Unit
        override suspend fun eraseAll() = Unit
        override fun localFilesSize(): Long = 0
        override fun forgetLocalFiles() = Unit
        override suspend fun importHistory(chats: Map<String, List<ChatMessage>>) {
            imported += chats
        }
    }

    /** Сервер переноса в памяти (как server/lib/transfer.mjs, без проверок авторизации). */
    internal class FakeTransferServer {
        var registeredKey: String? = null
        var claim: JsonObject? = null
        var cancelled = false
        var deleted = false
        var emptyTransfer = false
        private var committed = false
        private var box: String = "{}"
        private val parts = mutableListOf<String>()

        fun reply(request: BackendRequest): BackendResponse {
            // Путь без адреса сервера.
            val path = request.url.substringAfter("example.test/")
            return if (path.startsWith("v1/devices/history")) history(request, path) else auth(request, path)
        }

        /** Вход и заявка на перенос. */
        private fun auth(request: BackendRequest, path: String): BackendResponse = when {
            path == "v1/auth/challenge" -> ok("""{"challenge":"c-1","expires_at":0}""")
            path.startsWith("v1/auth/transfer/") && request.method == "GET" -> when {
                cancelled -> BackendResponse(404, """{"code":"transfer_invalid","error":"x"}""")
                committed -> ok("""{"state":"committed"}""")
                registeredKey != null -> ok("""{"state":"pending"}""")
                else -> ok("""{"state":"waiting"}""")
            }
            path == "v1/auth/transfer/claim" -> {
                claim = Json.parseToJsonElement(request.body.orEmpty()).jsonObject
                ok("""{"device_id":"$PHONE_ID","account_id":"a","token":"claimed-token","token_expires_at":0}""")
            }
            path == "v1/account/transfer" -> {
                val body = Json.parseToJsonElement(request.body.orEmpty()).jsonObject
                registeredKey = body["public_key"]!!.jsonPrimitive.content
                BackendResponse(201, """{"transfer_id":"t1","expires_at":0}""")
            }
            path == "v1/account/transfer/t1/commit" -> {
                committed = true
                BackendResponse(204, "")
            }
            else -> ok("{}")
        }

        /** Пакет переноса: создать, части, список, скачать, стереть. */
        private fun history(request: BackendRequest, path: String): BackendResponse {
            return when {
                path == "v1/devices/history" && request.method == "POST" -> {
                    box = Json.parseToJsonElement(request.body.orEmpty()).jsonObject["box"].toString()
                    BackendResponse(201, """{"id":"pkg","part_bytes":524316}""")
                }
                path.startsWith("v1/devices/history/pkg/parts/") && request.method == "PUT" -> {
                    parts += request.body.orEmpty()
                    ok("""{"received":1,"complete":false}""")
                }
                path == "v1/devices/history?kind=transfer" -> if (emptyTransfer) {
                    ok("""{"transfers":[]}""")
                } else {
                    ok(
                        """{"transfers":[{"id":"pkg","size":1,"parts":${parts.size},"box":$box,""" +
                            """"created_at":0,"kind":"transfer"}]}""",
                    )
                }
                path.startsWith("v1/devices/history/pkg/parts/") -> ok(parts[path.substringAfterLast('/').toInt()])
                path == "v1/devices/history/pkg" -> {
                    deleted = true
                    ok("""{"removed":true}""")
                }
                else -> ok("{}")
            }
        }

        private fun ok(body: String) = BackendResponse(200, body)
    }

    private companion object {
        const val PHONE_ID = "11111111-2222-3333-4444-555555555555"
    }
}
