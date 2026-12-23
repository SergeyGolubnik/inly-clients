/*
 * HttpMessagesBackendTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет маршруты сообщений на примерах контракта: тело отправки, разбор ленты и ответа, квитанция,
 * правка, реакция (включая явный `null`), закреп; причины отказов (`MessageFailure`).
 * Зачем: ошибка здесь — сообщение, которое не дошло, дубль при повторе или чужой текст отказа (ERR-0265 iOS).
 * Связи: проверяет HttpMessagesBackend и MessageFailure с FakeBackendTransport и фикстурами `messages.*`.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.core.util.WallClock
import chat.inly.messenger.models.messages.ArrivalKind
import chat.inly.messenger.models.messages.ArrivalMark
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.SosKind
import chat.inly.messenger.models.messages.SosMark
import chat.inly.messenger.services.backend.ApiFixtures
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendRequest
import chat.inly.messenger.services.backend.BackendResponse
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.DeviceIdentity
import chat.inly.messenger.services.backend.FakeAuth
import chat.inly.messenger.services.backend.FakeBackendTransport
import chat.inly.messenger.services.backend.HttpBackendClient
import chat.inly.messenger.services.backend.MemoryDeviceKey
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto
import chat.inly.messenger.services.backend.dto.SendRequestDto
import chat.inly.messenger.services.testing.FakeDispatcherProvider
import chat.inly.messenger.services.testing.InMemorySecureStore
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_OK

/** Тесты маршрутов сообщений. */
class HttpMessagesBackendTest {
    /** Хранилище секретов в памяти. */
    private val store = InMemorySecureStore()

    /** Ответ сервера на маршрут сообщений; тест может заменить. */
    private var reply: (BackendRequest) -> BackendResponse = { BackendResponse(HTTP_OK, "{}") }

    /** Транспорт: регистрация выдаёт токен, остальное — ответ теста. */
    private val transport = FakeBackendTransport { request ->
        if (FakeAuth.handles(request)) {
            FakeAuth.reply(request, DEVICE_TOKEN)
        } else {
            reply(request)
        }
    }

    /** Отметка и точка уходят только конвертами: в теле запроса нет ни фразы, ни координат; без ключей — отказ. */
    @Test
    fun cardsNeverReachHttpInTheClear() = runTest {
        reply = { BackendResponse(HTTP_OK, ApiFixtures.read("messages.response")) }
        val mark = ArrivalMark(ArrivalKind.HOME, "HOME_PHRASE", "2026-12-22T18:05:00+03:00")
        val plain = OutgoingMessage("k", "c", "FALLBACK_TEXT", null, null, false, null)
        val point = ChatLocation(55.7654, 37.6543, 10, 100, 900)
        for (message in listOf(plain.copy(arrivalMark = mark), plain.copy(location = point))) {
            assertTrue(backend().send(message) is BackendResult.Failure)
            assertTrue(transport.requests.none { "FALLBACK_TEXT" in it.body.orEmpty() })
            val envelopes = listOf(EnvelopeOutDto(to = "peer", deviceNo = 1, type = "msg", body = "AA=="))
            assertTrue(backend().send(message.copy(envelopes = envelopes)) is BackendResult.Success)
            val body = transport.requests.last().body.orEmpty()
            assertTrue(body, "AA==" in body)
            for (secret in listOf("FALLBACK_TEXT", "HOME_PHRASE", "55.7654", "37.6543", "location", "arrival")) {
                assertFalse(secret, secret in body)
            }
        }
    }

    /** SOS (C-0117): серверу открыт только вид для громкого пуша, номер и время — нет. */
    @Test
    fun sosShowsOnlyItsKind() = runTest {
        reply = { BackendResponse(HTTP_OK, ApiFixtures.read("messages.response")) }
        val mark = SosMark(SosKind.ON, "SOS_NUMBER", "2026-12-23T18:05:00+03:00")
        val message = OutgoingMessage("k", "c", "FALLBACK_TEXT", null, null, false, null, sos = mark)
        assertTrue(backend().send(message) is BackendResult.Failure)
        assertTrue(transport.requests.isEmpty())
        val envelopes = listOf(EnvelopeOutDto(to = "peer", deviceNo = 1, type = "msg", body = "AA=="))
        assertTrue(backend().send(message.copy(envelopes = envelopes)) is BackendResult.Success)
        val body = transport.requests.last().body.orEmpty()
        assertTrue(body, "\"sos\":\"on\"" in body)
        for (secret in listOf("FALLBACK_TEXT", "SOS_NUMBER", "18:05")) assertFalse(secret, secret in body)
    }

    /** Отправка уходит телом контракта, ответ разбирается в id, курсор и язык получателя. */
    @Test
    fun sendUsesContractBodyAndParsesReply() = runTest {
        // Дано: сервер отвечает примером контракта.
        reply = { BackendResponse(HTTP_OK, ApiFixtures.read("messages.response")) }
        // Сообщение из примера запроса.
        val example = decodeSend(ApiFixtures.read("messages.request"))

        // Когда: отправлено то же сообщение.
        val result = backend().send(
            OutgoingMessage(
                example.clientId,
                checkNotNull(example.contactId),
                example.text.orEmpty(),
                example.lang,
                null,
                false,
                null
            ),
        )

        // Тогда: POST /v1/messages с токеном и телом из контракта; в ответе id, курсор и язык.
        val request = transport.requests.last()
        assertEquals("POST", request.method)
        assertEquals(DEVICE_TOKEN, request.bearer)
        assertTrue(request.url.endsWith(BackendEndpoint.MESSAGES))
        assertEquals(example, decodeSend(checkNotNull(request.body)))
        // Принятое сообщение.
        val sent = (result as BackendResult.Success).value
        assertEquals("c3d4e5f6-a7b8-4c9d-8e0f-1a2b3c4d5e6f", sent.id)
        assertEquals(42L, sent.seq)
        assertEquals("en", sent.targetLanguage)
    }

    /** Лента: запись из примера разбирается, курсор и «есть ещё» берутся из ответа. */
    @Test
    fun feedParsesItemsAndCursor() = runTest {
        // Дано: сервер отвечает примером ленты.
        reply = { BackendResponse(HTTP_OK, ApiFixtures.read("messages.feed")) }

        // Когда: запрошена лента после курсора 41.
        val result = backend().feed(since = 41, limit = FEED_LIMIT)

        // Тогда: GET с курсором и лимитом, одна входящая запись с текстом.
        val request = transport.requests.last()
        assertEquals("GET", request.method)
        assertTrue(request.url.endsWith("v1/messages?since=41&limit=$FEED_LIMIT"))
        // Порция ленты.
        val page = (result as BackendResult.Success).value
        assertEquals(42L, page.next)
        assertFalse(page.more)
        // Единственная запись.
        val item = page.items.single()
        assertFalse(item.outgoing)
        assertEquals("Привет! Как дела?", item.text)
        assertEquals("ru", item.sourceLanguage)
        assertEquals(false, item.pinned)
        assertNull(item.attachment)
        assertEquals(EXAMPLE_CREATED_AT, item.createdAt)
    }

    /** Запись ленты с вложением: вид, размеры и «лежит на сервере»; неизвестный вид вложения не ломает запись. */
    @Test
    fun feedParsesAttachmentAndSkipsUnknownKind() = runTest {
        // Дано: лента с фото и с вложением неизвестного вида.
        reply = { BackendResponse(HTTP_OK, FEED_WITH_ATTACHMENTS) }

        // Когда: загружена лента.
        val page = (backend().feed(0, FEED_LIMIT) as BackendResult.Success).value

        // Тогда: у первой записи фото с размерами, у второй вложения нет (вид неизвестен).
        val photo = checkNotNull(page.items[0].attachment)
        assertEquals("image", photo.kind.wire)
        assertEquals(PHOTO_WIDTH, photo.width)
        assertEquals("a1b2c3d4-0000-4000-8000-000000000001", photo.serverId)
        assertTrue(photo.available)
        assertNull(page.items[1].attachment)
    }

    /** Квитанция и действия над сообщением идут своими методами и путями. */
    @Test
    fun actionsUseContractRoutes() = runTest {
        // Дано: сервер отвечает пустым объектом.
        val backend = backend()

        // Когда: квитанция, правка, удаление, закреп.
        backend.acknowledge(listOf("a", "b"), read = true, cursor = 7)
        backend.edit("m1", "новый", "c1")
        backend.deleteForEveryone("m1")
        backend.pin("m1", pinned = true)

        // Тогда: методы и пути контракта; квитанция несёт курсор.
        val sent = transport.requests.drop(1)
        assertEquals(listOf("POST", "PATCH", "DELETE", "POST"), sent.map { it.method })
        assertTrue(sent[0].url.endsWith("v1/messages/ack"))
        assertEquals("""{"ids":["a","b"],"read":true,"seq":7}""", sent[0].body)
        assertEquals("""{"text":"новый"}""", sent[1].body)
        assertTrue(sent[3].url.endsWith("v1/messages/m1/pin"))
        assertEquals("""{"pinned":true}""", sent[3].body)
    }

    /** Реакция: «снять» уходит явным `null`, иначе сервер не отличит её от пустого тела. */
    @Test
    fun reactionClearSendsExplicitNull() = runTest {
        // Когда: поставлена и снята реакция.
        val backend = backend()
        backend.react("m1", "👍")
        backend.react("m1", null)

        // Тогда: во втором теле `emoji` равен `null`.
        val bodies = transport.requests.drop(1).map { it.body }
        assertEquals("""{"emoji":"👍"}""", bodies[0])
        assertEquals("""{"emoji":null}""", bodies[1])
    }

    /** Отказы сервера сводятся к причинам по коду, а не по статусу; незнакомое — «другое». */
    @Test
    fun failuresMapByCode() {
        // Дано: ответы с кодами контракта и с неизвестным кодом.
        val cases = mapOf(
            "peer_blocked" to MessageFailure.PEER_BLOCKED,
            "peer_outdated" to MessageFailure.PEER_OUTDATED,
            "peer_deleted" to MessageFailure.PEER_DELETED,
            "message_rejected" to MessageFailure.REJECTED,
            "message_too_long" to MessageFailure.TOO_LONG,
            "too_many_messages" to MessageFailure.TOO_MANY,
            "balance_empty" to MessageFailure.BALANCE_EMPTY,
            "attachment_too_large" to MessageFailure.ATTACHMENT_TOO_LARGE,
            "attachment_type" to MessageFailure.ATTACHMENT_TYPE,
            "attachment_rejected" to MessageFailure.ATTACHMENT_REJECTED,
            "attachments_quota" to MessageFailure.ATTACHMENTS_QUOTA,
            "storage_full" to MessageFailure.ATTACHMENTS_QUOTA,
            "something_new" to MessageFailure.SERVER,
        )

        // Тогда: каждый код даёт свою причину.
        for ((code, expected) in cases) {
            // Отказ сервера с этим кодом.
            val error = BackendError.Http(HTTP_FORBIDDEN, BackendErrorCode.fromRaw(code), "x", null)
            assertEquals(code, expected, MessageFailure.from(error))
        }
        assertEquals(MessageFailure.NETWORK, MessageFailure.from(BackendError.Network))
    }

    /** Повтор помогает при сети, частоте и сбое сервера, но не при блоке, модерации и больших файлах. */
    @Test
    fun retryableOnlyForTransientFailures() {
        assertTrue(MessageFailure.NETWORK.isRetryable)
        assertTrue(MessageFailure.TOO_MANY.isRetryable)
        assertTrue(MessageFailure.SERVER.isRetryable)
        assertFalse(MessageFailure.PEER_BLOCKED.isRetryable)
        assertFalse(MessageFailure.REJECTED.isRetryable)
        assertFalse(MessageFailure.ATTACHMENT_TOO_LARGE.isRetryable)
        assertEquals(MessageFailure.SERVER, MessageFailure.fromCode("не такого кода"))
        assertEquals(MessageFailure.PEER_BLOCKED, MessageFailure.fromCode("peer_blocked"))
    }

    /** Запросы с токеном устройства на хранилище и транспорте теста. */
    private fun TestScope.gateway(): AuthorizedGateway = HttpBackendClient(
        transport = transport,
        identity = DeviceIdentity(
            store,
            MemoryDeviceKey(),
            FakeDispatcherProvider(StandardTestDispatcher(testScheduler)),
        ),
        baseUrl = { "https://example.test" },
    ).gateway

    /** Тело отправки из JSON. */
    private fun decodeSend(json: String): SendRequestDto =
        BackendJson.format.decodeFromString(SendRequestDto.serializer(), json)

    /** Маршруты сообщений. */
    private fun TestScope.backend(): HttpMessagesBackend = HttpMessagesBackend(gateway(), WallClock { WALL_NOW })

    /** Значения тестов. */
    private companion object {
        /** Токен устройства, который выдаёт «сервер». */
        const val DEVICE_TOKEN = "token-1"

        /** Размер порции ленты в тесте. */
        const val FEED_LIMIT = 200

        /** `created_at` примера контракта. */
        const val EXAMPLE_CREATED_AT = 1_760_500_000L

        /** Остаток кошелька после перевода в примере контракта. */
        const val EXAMPLE_BALANCE = 44

        /** Ширина фото в ленте теста. */
        const val PHOTO_WIDTH = 1024

        /** Часы теста: нужны только записям без `created_at`. */
        const val WALL_NOW = 1_760_600_000L

        /** Лента с фото и вложением неизвестного вида. */
        val FEED_WITH_ATTACHMENTS = """
            {"messages":[
              {"id":"c1","seq":1,"contact_id":"k1","direction":"in","text":"фото","created_at":1,
               "attachment":{"id":"A1B2C3D4-0000-4000-8000-000000000001","kind":"image","mime":"image/jpeg",
                             "size":2048,"width":$PHOTO_WIDTH,"height":768,"available":true}},
              {"id":"c2","seq":2,"contact_id":"k1","direction":"in","text":"?","created_at":2,
               "attachment":{"id":"x","kind":"hologram","mime":"x/y","size":1,"available":true}}
            ],"next":2,"more":false}
        """.trimIndent()
    }
}
