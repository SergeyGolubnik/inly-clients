/*
 * HttpCommunicationBackendTest.kt
 * Inly Android · Services · Тесты · Общение
 *
 * Что делает: проверяет маршруты «Общения» на фейковом транспорте: приглашение, погашение, ссылка, контакты, блоки,
 * фото профиля — путь, метод, токен устройства, тело и разбор ответов по примерам контракта (ApiFixtures).
 * Зачем: пути и поля должны совпадать с GlassesVoice `backend/API.md` байт в байт: иначе контакт не добавится на
 * живом сервере, хотя заглушка отвечает.
 * Связи: проверяет HttpCommunicationBackend поверх HttpBackendClient, DeviceIdentity, InMemorySecureStore.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.models.communication.BlockKind
import chat.inly.messenger.models.communication.LinkKind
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
import chat.inly.messenger.services.backend.dto.InviteRequest
import chat.inly.messenger.services.testing.FakeDispatcherProvider
import chat.inly.messenger.services.testing.InMemorySecureStore
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection.HTTP_GONE
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.util.Base64

/** Тесты маршрутов «Общения». */
class HttpCommunicationBackendTest {
    /** Хранилище секретов в памяти. */
    private val store = InMemorySecureStore()

    /** Ответ сервера на маршрут «Общения»; тест может заменить. */
    private var reply: (BackendRequest) -> BackendResponse = { BackendResponse(HTTP_OK, "{}") }

    /** Транспорт: регистрация выдаёт токен, остальное — ответ теста. */
    private val transport = FakeBackendTransport { request ->
        if (FakeAuth.handles(request)) {
            FakeAuth.reply(request, DEVICE_TOKEN)
        } else {
            reply(request)
        }
    }

    /** Приглашение уходит со своим языком и именем, ответ разбирается в билет с кодом, ссылкой и сроком. */
    @Test
    fun createInviteSendsContractBodyAndParsesTicket() = runTest {
        // Дано: сервер отвечает примером контракта.
        reply = { BackendResponse(HTTP_OK, ApiFixtures.read("invites.response")) }

        // Когда: создан код со своим языком и именем.
        val result = backend().createInvite(language = "ru", label = "Аня")

        // Тогда: POST /v1/invites с токеном и телом из контракта, билет — как в примере.
        val request = transport.requests.last()
        assertEquals("POST", request.method)
        assertEquals(DEVICE_TOKEN, request.bearer)
        assertTrue(request.url.endsWith(BackendEndpoint.INVITES))
        assertEquals(
            BackendJson.format.decodeFromString(InviteRequest.serializer(), ApiFixtures.read("invites.request")),
            BackendJson.format.decodeFromString(InviteRequest.serializer(), checkNotNull(request.body)),
        )
        // Приглашение из ответа.
        val ticket = (result as BackendResult.Success).value
        assertEquals("7K2M9QXA", ticket.code)
        assertEquals("7K2M-9QXA", ticket.displayCode)
        assertEquals("https://inly.chat/c/7K2M9QXA", ticket.url)
        assertEquals(1_790_259_200L, ticket.expiresAt)
    }

    /** Пустое имя в запрос не попадает. */
    @Test
    fun blankLabelIsOmitted() = runTest {
        // Дано: ответ — пример контракта.
        reply = { BackendResponse(HTTP_OK, ApiFixtures.read("invites.response")) }

        // Когда: имя из пробелов.
        backend().createInvite(language = "ru", label = "  ")

        // Тогда: в теле нет поля label.
        assertTrue("label" !in checkNotNull(transport.requests.last().body))
    }

    /** Погашение: контакт и имя пригласившего из примера контракта. */
    @Test
    fun redeemParsesContactAndLabel() = runTest {
        // Дано: сервер отвечает примером погашения.
        reply = { BackendResponse(HTTP_OK, ApiFixtures.read("invites.redeem.response")) }

        // Когда: погашен код.
        val result = backend().redeem("7K2M9QXA")

        // Тогда: POST /v1/invites/<код>/redeem, контакт и «Аня».
        val request = transport.requests.last()
        assertEquals("POST", request.method)
        assertTrue(request.url.endsWith("v1/invites/7K2M9QXA/redeem"))
        // Итог погашения.
        val redeemed = (result as BackendResult.Success).value
        assertEquals("5f0c1d2e-3a4b-4c5d-8e6f-7a8b9c0d1e2f", redeemed.contact.id)
        assertEquals("Аня", redeemed.fromLabel)
        assertNull(redeemed.contact.avatarVersion)
    }

    /** Отказ погашения приходит кодом контракта. */
    @Test
    fun redeemRefusalKeepsCode() = runTest {
        // Дано: срок приглашения вышел.
        reply = { BackendResponse(HTTP_GONE, """{"code":"invite_expired","error":"x"}""") }

        // Когда: погашен код.
        val result = backend().redeem("7K2M9QXA")

        // Тогда: ошибка с кодом invite_expired.
        val error = (result as BackendResult.Failure).error as BackendError.Http
        assertEquals(BackendErrorCode.INVITE_EXPIRED, error.code)
    }

    /** Ссылка с приглашением и ссылка со звонком разбираются; неизвестный вид — отказ. */
    @Test
    fun linkParsesContactAndCall() = runTest {
        // Когда: сервер отвечает приглашением.
        reply = { BackendResponse(HTTP_OK, ApiFixtures.read("links.contact.response")) }
        // Контакт под тестом.
        val contact = (backend().link("7K2M9QXA") as BackendResult.Success).value

        // Тогда: GET /v1/links/<код>, приглашение от «Ани».
        assertEquals("GET", transport.requests.last().method)
        assertEquals(LinkKind.CONTACT, contact.kind)
        assertEquals("Аня", contact.fromLabel)
        assertEquals("7K2M-9QXA", contact.displayCode)

        // Когда: сервер отвечает звонком.
        reply = { BackendResponse(HTTP_OK, ApiFixtures.read("links.call.response")) }
        // Ссылка-звонок.
        val call = (backend().link("7K2M9QXA") as BackendResult.Success).value

        // Тогда: звонок с номером.
        assertEquals(LinkKind.CALL, call.kind)
        assertEquals("0b8f3c1a-2d4e-4f60-9a7b-8c9d0e1f2a3b", call.callId)

        // Когда: вид новее приложения.
        reply = { BackendResponse(HTTP_OK, """{"kind":"video-room","state":"open"}""") }

        // Тогда: ответ не разобран.
        assertEquals(BackendResult.Failure(BackendError.Malformed), backend().link("7K2M9QXA"))
    }

    /** Список контактов, правка, блок, удаление: методы и пути как в контракте. */
    @Test
    fun contactRoutesUseContractMethods() = runTest {
        // Дано: сервер отвечает одним контактом из примера.
        val contact = ApiFixtures.read("invites.redeem.response")
            .substringAfter("\"contact\":").substringBeforeLast(", \"from_label\"")
        reply = { BackendResponse(HTTP_OK, """{"contacts":[$contact],"blocked":true}""") }

        // Когда: список, правка «Без звука», блок, разблок, удаление.
        val list = (backend().contacts() as BackendResult.Success).value
        backend().updateContact("c1", muted = true)
        backend().setBlocked("c1", blocked = true)
        backend().setBlocked("c1", blocked = false)
        backend().deleteContact("c1")

        // Тогда: один контакт; последовательность методов и путей — по контракту.
        assertEquals(1, list.size)
        assertEquals(
            listOf(
                "GET v1/contacts",
                "PATCH v1/contacts/c1",
                "POST v1/contacts/c1/block",
                "DELETE v1/contacts/c1/block",
                "DELETE v1/contacts/c1",
            ),
            transport.requests.drop(1).map { it.method + " " + it.url.substringAfter(".test/") },
        )
        // Тело правки содержит только присланное поле.
        val patch = checkNotNull(transport.requests.first { it.method == "PATCH" }.body)
        assertEquals("""{"muted":true}""", patch)
    }

    /** Блоки: контакт и гость; снятие — DELETE по id. */
    @Test
    fun blocksParseGuestAndContact() = runTest {
        // Дано: пример контракта с гостем.
        reply = { BackendResponse(HTTP_OK, ApiFixtures.read("blocks.response")) }

        // Когда: загружены блоки.
        val blocks = (backend().blocks() as BackendResult.Success).value

        // Тогда: один гость на 24 часа.
        assertEquals(1, blocks.size)
        assertEquals(BlockKind.GUEST, blocks.single().kind)
        assertEquals(1_790_259_200L, blocks.single().expiresAt)
        assertNull(blocks.single().contactId)
    }

    /** Фото: 404 — «нет фото»; байты приходят из base64 транспорта; загрузка уходит base64 JPEG. */
    @Test
    fun avatarRoutesHandleFilesAndMissing() = runTest {
        // Дано: фото контакта нет.
        reply = { BackendResponse(HTTP_NOT_FOUND, """{"code":"not_found","error":"x"}""") }

        // Когда/тогда: 404 — не ошибка, а «фото нет»; запрос просит файл.
        assertEquals(BackendResult.Success(null), avatars().contactAvatar("c1"))
        assertTrue(transport.requests.last().binary)

        // Дано: фото есть — транспорт отдал base64.
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3)
        reply = { BackendResponse(HTTP_OK, Base64.getEncoder().encodeToString(jpeg)) }

        // Когда/тогда: байты совпадают.
        assertArrayEquals(jpeg, (avatars().myAvatar() as BackendResult.Success).value)

        // Когда: фото загружено.
        reply = { BackendResponse(HTTP_OK, """{"avatar_version":3}""") }
        // Версия фото.
        val version = (avatars().uploadAvatar(jpeg) as BackendResult.Success).value

        // Тогда: PUT с base64 в поле image, версия 3.
        val put = transport.requests.last()
        assertEquals("PUT", put.method)
        assertEquals("""{"image":"${Base64.getEncoder().encodeToString(jpeg)}"}""", put.body)
        assertEquals(3, version)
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

    /** Маршруты приглашений, контактов и блоков. */
    private fun TestScope.backend(): HttpCommunicationBackend = HttpCommunicationBackend(gateway())

    /** Маршруты фото профиля. */
    private fun TestScope.avatars(): HttpAvatarBackend = HttpAvatarBackend(gateway())

    /** Значения тестов. */
    private companion object {
        /** Токен устройства, который выдаёт «сервер». */
        const val DEVICE_TOKEN = "token-1"
    }
}
