/*
 * DeviceChannelTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет канал устройства: подключение с билетом, разбор кадров (`hello`, `sync`, `typing`,
 * `presence`, `profile`), пропуск лишних кадров, отправку только при открытом сокете, переподключение с растущими
 * паузами и отказ «сообщения выключены» без повторов.
 * Зачем: канал — единственный способ узнать о новом сообщении при открытом приложении; тихий обрыв без
 * переподключения оставил бы чат «мёртвым» (ERR-0202 iOS).
 * Связи: проверяет DeviceChannel, DeviceChannelParser и DeviceChannelTicket с FakeDeviceChannelTransport.
 */

package chat.inly.messenger.services.messages

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты канала устройства. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeviceChannelTest {
    /** Диспетчер теста. */
    private val dispatcher = StandardTestDispatcher()

    /** Область канала на диспетчере теста. */
    private val scope = CoroutineScope(dispatcher + SupervisorJob())

    /** Сокет теста. */
    private val transport = FakeDeviceChannelTransport()

    /** События канала по порядку. */
    private val events = mutableListOf<DeviceChannelEvent>()

    /** Сколько раз канал открывался. */
    private var opens = 0

    /** Останавливает область теста. */
    @After
    fun tearDown() {
        scope.cancel()
    }

    /** Подключение идёт на адрес из билета с токеном; после открытия сокета канал открыт и зовёт `onOpen`. */
    @Test
    fun connectsWithTicketAndReportsOpen() = runTest(dispatcher) {
        // Дано: канал с билетом.
        val channel = channel()

        // Когда: канал запущен, сокет открылся.
        channel.start()
        runCurrent()
        transport.open()
        runCurrent()

        // Тогда: адрес и токен из билета, канал открыт, `onOpen` один раз.
        assertEquals(listOf("wss://example.test/v1/ws"), transport.connects)
        assertEquals(listOf("token-1"), transport.tokens)
        assertTrue(channel.isOpen)
        assertEquals(1, opens)
    }

    /** Кадры сервера разбираются в события; служебные и неизвестные пропускаются. */
    @Test
    fun parsesServerFrames() = runTest(dispatcher) {
        // Дано: открытый канал.
        val channel = channel()
        channel.start()
        runCurrent()
        transport.open()

        // Когда: сервер прислал кадры.
        transport.receive(
            """{"type":"hello","seq":5,"presence":[{"contact_id":"ABC","online":true,"last_seen_at":9}]}""",
        )
        transport.receive("""{"type":"sync","seq":6}""")
        transport.receive("""{"type":"typing","contact_id":"abc","on":true}""")
        transport.receive("""{"type":"presence","contact_id":"abc","online":false,"last_seen_at":null}""")
        transport.receive("""{"type":"profile","contact_id":"abc","avatar_version":3}""")
        transport.receive("""{"type":"pong"}""")
        transport.receive("не JSON")
        runCurrent()

        // Тогда: пять событий в порядке прихода, id контактов в нижнем регистре.
        assertEquals(
            listOf(
                DeviceChannelEvent.Hello(5, mapOf("abc" to PeerPresence(true, 9))),
                DeviceChannelEvent.Sync(6),
                DeviceChannelEvent.Typing("abc", true),
                DeviceChannelEvent.Presence("abc", PeerPresence(false, null)),
                DeviceChannelEvent.Profile("abc", 3),
            ),
            events,
        )
        assertNull(DeviceChannelParser.parse("""{"type":"profile"}"""))
        // Входящий звонок кадром канала (C-0027): id в нижнем регистре, контакт может быть null; без call_id — мимо.
        assertEquals(
            DeviceChannelEvent.Call("c1", "abc", true),
            DeviceChannelParser.parse("""{"type":"call","call_id":"C1","contact_id":"ABC","video":true}"""),
        )
        assertEquals(
            DeviceChannelEvent.Call("c2", null, false),
            DeviceChannelParser.parse("""{"type":"call","call_id":"c2","contact_id":null,"video":false}"""),
        )
        assertNull(DeviceChannelParser.parse("""{"type":"call"}"""))
    }

    /** Кадр уходит только в открытый канал: до открытия «печатает…» не копится. */
    @Test
    fun sendsOnlyWhenOpen() = runTest(dispatcher) {
        // Дано: запущенный, но ещё не открытый канал.
        val channel = channel()
        channel.start()
        runCurrent()

        // Когда: кадр отправлен до и после открытия.
        channel.send("до")
        runCurrent()
        transport.open()
        runCurrent()
        channel.send("после")
        runCurrent()

        // Тогда: ушёл только второй.
        assertEquals(listOf("после"), transport.sent)
    }

    /** Обрыв ведёт к переподключению с растущими паузами; после открытия счёт пауз начинается заново. */
    @Test
    fun reconnectsWithGrowingPauses() = runTest(dispatcher) {
        // Дано: открытый канал с паузами 10 и 20 мс.
        val channel = channel(delays = listOf(PAUSE_FIRST, PAUSE_SECOND))
        channel.start()
        runCurrent()
        transport.open()
        runCurrent()

        // Когда: сервер оборвал соединение (1006) и ещё раз при повторе.
        transport.closeFromServer(ABNORMAL)
        runCurrent()
        assertEquals(1, transport.connects.size)
        advanceTimeBy(PAUSE_FIRST)
        runCurrent()
        transport.closeFromServer(ABNORMAL)
        runCurrent()
        advanceTimeBy(PAUSE_FIRST)
        runCurrent()

        // Тогда: после первой паузы второе подключение; вторая пауза длиннее, третье подключение ещё не началось.
        assertEquals(2, transport.connects.size)
        advanceTimeBy(PAUSE_SECOND)
        runCurrent()
        assertEquals(3, transport.connects.size)
        assertFalse(channel.isOpen)
    }

    /** «Сообщения выключены» (4503) — без повторов до следующего запуска. */
    @Test
    fun messagesOffStopsRetrying() = runTest(dispatcher) {
        // Дано: открытый канал.
        val channel = channel()
        channel.start()
        runCurrent()
        transport.open()
        runCurrent()

        // Когда: сервер закрыл с кодом 4503.
        transport.closeFromServer(MESSAGES_OFF)
        runCurrent()
        advanceTimeBy(ONE_MINUTE)
        runCurrent()

        // Тогда: подключение одно, канал закрыт.
        assertEquals(1, transport.connects.size)
        assertFalse(channel.isOpen)
    }

    /** `stop` закрывает сокет и отменяет переподключение. */
    @Test
    fun stopClosesAndCancelsRetry() = runTest(dispatcher) {
        // Дано: оборвавшийся канал ждёт повтора.
        val channel = channel(delays = listOf(PAUSE_FIRST))
        channel.start()
        runCurrent()
        transport.open()
        runCurrent()
        transport.closeFromServer(ABNORMAL)
        runCurrent()

        // Когда: канал остановлен.
        channel.stop()
        runCurrent()
        advanceTimeBy(ONE_MINUTE)
        runCurrent()

        // Тогда: нового подключения нет.
        assertEquals(1, transport.connects.size)
        assertEquals(1, transport.closes)
    }

    /** Билет по адресу сервера: схема сокета и путь канала. */
    @Test
    fun ticketBuildsSocketUrl() {
        assertEquals("wss://inly.chat/v1/ws", DeviceChannelTicket.of("https://inly.chat/", "t", "v1/ws").url)
        assertEquals("ws://localhost:8080/v1/ws", DeviceChannelTicket.of("http://localhost:8080", "t", "v1/ws").url)
    }

    /** Канал над сокетом теста с паузами [delays]. */
    private fun TestScope.channel(delays: List<Long> = listOf(0L)): DeviceChannel =
        DeviceChannel(
            transport = transport,
            ticket = { DeviceChannelTicket.of("https://example.test", "token-1", "v1/ws") },
            scope = scope,
            delaysMillis = delays,
        ).also { channel ->
            channel.onEvent = { events.add(it) }
            channel.onOpen = { opens += 1 }
        }

    /** Значения тестов. */
    private companion object {
        /** Первая пауза переподключения, мс. */
        const val PAUSE_FIRST = 10L

        /** Вторая пауза переподключения, мс. */
        const val PAUSE_SECOND = 20L

        /** Минута ожидания, мс. */
        const val ONE_MINUTE = 60_000L

        /** Обрыв без закрытия. */
        const val ABNORMAL = 1006

        /** «Сообщения выключены». */
        const val MESSAGES_OFF = 4503
    }
}
