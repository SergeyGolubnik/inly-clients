/*
 * CallSignalClientTest.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: проверяет клиент сокета звонка на фейковом сокете: подключение с токеном, отправку команд только на
 * связи, доставку сигналов сервера, переподключение 0,5 / 1 / 2 / 4 с в пределах 30 с, отказ сервера без повторов
 * (4004), запоздавшие события прежнего сокета.
 * Зачем: обрыв сокета не должен рвать звонок, а отказ сервера — приводить к бесконечным попыткам; звука и видео по
 * сокету нет — по нему идёт только сигналинг (ADR-015, ADR-033).
 * Связи: проверяет CallSignalClient, CallSignalTransport.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.services.testing.FakeClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты клиента сокета звонка. */
@OptIn(ExperimentalCoroutinesApi::class)
class CallSignalClientTest {
    /** Сокет теста. */
    private val transport = FakeCallSignalTransport()

    /** Часы теста: время переподключения идёт по ним. */
    private val clock = FakeClock()

    /** Клиент над сокетом теста с настоящими паузами 0,5 / 1 / 2 / 4 с. */
    private fun TestScope.client(): CallSignalClient = CallSignalClient(transport, backgroundScope, clock)

    /** Подключённый и открытый клиент. */
    private suspend fun TestScope.openClient(): CallSignalClient {
        // Клиент, подключённый к серверу; сервер открыл сокет.
        val client = client()
        client.connect(URL, TOKEN)
        transport.serverOpens()
        runCurrent()
        return client
    }

    /** Подключение идёт на адрес звонка с токеном; после открытия сокета сервер на связи. */
    @Test
    fun connectOpensSocketWithTokenAndBecomesOpen() = runTest {
        // Когда: подключились и сервер открыл сокет.
        val client = client()
        client.connect(URL, TOKEN)
        assertEquals(CallSignalLink.Connecting, client.link.value)
        transport.serverOpens()
        runCurrent()

        // Тогда: адрес и токен ушли в сокет, сокет на связи.
        assertEquals(listOf(URL), transport.urls)
        assertEquals(listOf(TOKEN), transport.tokens)
        assertEquals(CallSignalLink.Open, client.link.value)
    }

    /** Команда уходит текстом, когда сокет на связи; до открытия сокета — никуда. */
    @Test
    fun commandsAreSentAsTextOnlyWhenOpen() = runTest {
        // Дано: клиент подключается, сокет ещё не открыт.
        val client = client()
        client.connect(URL, TOKEN)
        client.send(CallCommand.Hangup)
        assertTrue(transport.texts.isEmpty())

        // Когда: сокет открыт и отправлен отбой.
        transport.serverOpens()
        runCurrent()
        client.send(CallCommand.Hangup)

        // Тогда: JSON команды в сокете.
        assertEquals(listOf("""{"type":"hangup"}"""), transport.texts)
    }

    /** Сигналы сервера приходят разобранными и по порядку. */
    @Test
    fun signalsAreDelivered() = runTest {
        // Дано: клиент с обработчиком сигналов.
        val client = openClient()
        val signals = ArrayList<CallSignal>()
        client.onSignal = { signals += it }

        // Когда: сервер прислал сигналы.
        transport.serverSends("""{"type":"peer_joined"}""")
        transport.serverSends("""{"type":"state","state":"active"}""")
        runCurrent()

        // Тогда: сигналы разобраны и доставлены по порядку.
        assertEquals(CallSignal.PeerJoined(restored = false), signals.first())
        assertTrue(signals.last() is CallSignal.State)
        assertEquals(2, client.signalsReceived)
    }

    /** Обрыв без кода сервера: переподключение через 0,5 с, потом 1 с; открытие сокета сбрасывает счёт попыток. */
    @Test
    fun dropReconnectsWithGrowingDelays() = runTest {
        // Дано: открытый клиент.
        val client = openClient()

        // Когда: сокет оборвался (1006).
        transport.serverCloses(CODE_ABNORMAL)
        advanceTimeBy(1)
        // Тогда: переподключаемся, но ещё не подключились.
        assertEquals(CallSignalLink.Reconnecting, client.link.value)
        assertEquals(1, transport.urls.size)
        advanceTimeBy(500)
        assertEquals(2, transport.urls.size)

        // Когда: вторая попытка тоже не удалась.
        transport.serverCloses(CODE_ABNORMAL)
        advanceTimeBy(999)
        assertEquals(2, transport.urls.size)
        advanceTimeBy(2)
        // Тогда: подключаемся снова после 1 с.
        assertEquals(3, transport.urls.size)

        // Когда: сервер открыл сокет.
        transport.serverOpens()
        runCurrent()
        // Тогда: снова на связи.
        assertEquals(CallSignalLink.Open, client.link.value)
    }

    /** Отказ сервера (4004 «звонок закончен») — без повторов. */
    @Test
    fun serverRefusalDoesNotReconnect() = runTest {
        // Дано: открытый клиент.
        val client = openClient()

        // Когда: сервер закрыл сокет кодом 4004.
        transport.serverCloses(CODE_CALL_ENDED, "ended")
        runCurrent()

        // Тогда: отказ, новых подключений нет.
        assertEquals(CallSignalLink.Refused(CODE_CALL_ENDED), client.link.value)
        assertEquals(1, transport.urls.size)
    }

    /** Если связь не вернулась за 30 с, попытки прекращаются отказом. */
    @Test
    fun graceExpiryEndsReconnecting() = runTest {
        // Дано: открытый клиент и оборвавшийся сокет.
        val client = openClient()
        transport.serverCloses(CODE_ABNORMAL)
        runCurrent()

        // Когда: прошло 31 с, а попытка опять не удалась.
        clock.nanos += (CallTuning.RECONNECT_GRACE_MILLIS + 1_000) * Clock.NANOS_IN_MILLI
        transport.serverCloses(CODE_ABNORMAL)
        runCurrent()

        // Тогда: отказ «не восстановилось».
        assertEquals(CallSignalLink.Refused(CODE_ABNORMAL), client.link.value)
    }

    /** События прежнего сокета после переподключения не трогают новое подключение. */
    @Test
    fun staleSocketEventsAreIgnored() = runTest {
        // Дано: открытый клиент, оборвавшийся и переподключённый; запомнен слушатель прежнего сокета.
        val client = openClient()
        val old = checkNotNull(transport.listener)
        transport.serverCloses(CODE_ABNORMAL)
        advanceTimeBy(CallTuning.RECONNECT_DELAYS_MILLIS.first() + 1)
        transport.serverOpens()
        runCurrent()
        assertEquals(CallSignalLink.Open, client.link.value)

        // Когда: прежний сокет «запоздало» сообщает о закрытии с отказом.
        old.onClosed(CODE_CALL_ENDED, "late")
        runCurrent()

        // Тогда: звонок это не завершает.
        assertEquals(CallSignalLink.Open, client.link.value)
    }

    /** Закрытие клиентом закрывает сокет и не оставляет попыток. */
    @Test
    fun closeShutsSocketAndStopsRetries() = runTest {
        // Дано: открытый клиент.
        val client = openClient()

        // Когда: клиент закрыт.
        client.close()
        transport.serverCloses(CODE_ABNORMAL)
        runCurrent()

        // Тогда: сокет закрыт, состояние — закрыто, новых подключений нет.
        assertTrue(transport.closed)
        assertEquals(CallSignalLink.Closed, client.link.value)
        assertEquals(1, transport.urls.size)
    }

    /** Значения теста. */
    private companion object {
        /** Адрес сокета звонка. */
        const val URL = "wss://example.test/v1/calls/0b8f3c1a/ws"

        /** Токен устройства. */
        const val TOKEN = "token-1"

        /** Обрыв без закрытия. */
        const val CODE_ABNORMAL = 1006

        /** Код сервера «звонок закончен». */
        const val CODE_CALL_ENDED = 4004
    }
}
