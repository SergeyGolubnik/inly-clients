/*
 * CallSignalParserTest.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: проверяет разбор сообщений реле и состояния звонка: `hello`/`state` по примеру контракта, события
 * собеседника, предупреждения, мусор и неизвестные типы.
 * Зачем: новые сообщения сервера не должны ронять звонок на старой сборке (ADR-A11), а состояние `ended` с причиной
 * должно доходить до экрана конца.
 * Связи: проверяет CallSignalParser, CallServerState; фикстура `calls.state.response` из GlassesVoice
 * `backend/API.md`.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.services.backend.ApiFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты разбора сигналов реле. */
class CallSignalParserTest {
    /** Состояние из примера контракта: закончено, причина, цена. */
    @Test
    fun stateFixtureParses() {
        // Когда: пример `GET /v1/calls/:id` разобран.
        val state = checkNotNull(CallSignalParser.state(ApiFixtures.read("calls.state.response")))

        // Тогда: закончен, положил звонящий, 145 токенов, ответили в 1790172830.
        assertEquals("ended", state.state)
        assertTrue(state.isOver)
        assertEquals(CallEndReason.HANGUP_CALLER, state.endReason)
        assertEquals(145, state.chargedCents)
        assertEquals(1_790_172_830L, state.answeredAt)
    }

    /** `hello` несёт ногу и состояние; `state` — только состояние. */
    @Test
    fun helloAndStateCarryServerState() {
        // Когда: пришли hello и state.
        val hello = CallSignalParser.parse("""{"type":"hello","leg":"caller","state":"ringing","max_seconds":3300}""")
        val state = CallSignalParser.parse("""{"type":"state","state":"active","answered_at":100}""")

        // Тогда: нога caller, звонит; затем активен с ответом в 100.
        assertEquals(CallSignal.Hello("caller", CallServerState("ringing", maxSeconds = 3300)), hello)
        assertEquals(CallSignal.State(CallServerState("active", answeredAt = 100)), state)
        assertTrue((hello as CallSignal.Hello).state.isRinging)
    }

    /** События собеседника: подключился, вернулся, оборвался, удержание, звук. */
    @Test
    fun peerEventsParse() {
        // Когда: разобраны сообщения собеседника.
        val joined = CallSignalParser.parse("""{"type":"peer_joined"}""")
        val restored = CallSignalParser.parse("""{"type":"peer_restored"}""")
        val degraded = CallSignalParser.parse("""{"type":"peer_degraded"}""")
        val hold = CallSignalParser.parse("""{"type":"peer_hold"}""")
        val resume = CallSignalParser.parse("""{"type":"peer_resume"}""")
        val mute = CallSignalParser.parse("""{"type":"peer_mute","on":true}""")

        // Тогда: каждое — своим сигналом.
        assertEquals(CallSignal.PeerJoined(restored = false), joined)
        assertEquals(CallSignal.PeerJoined(restored = true), restored)
        assertEquals(CallSignal.PeerDegraded, degraded)
        assertEquals(CallSignal.PeerHold(true), hold)
        assertEquals(CallSignal.PeerHold(false), resume)
        assertEquals(CallSignal.PeerMute(true), mute)
    }

    /** Предупреждение сервера о пределе звонка. */
    @Test
    fun warningsParse() {
        // Когда: разобрано предупреждение о пределе.
        val limit = CallSignalParser.parse("""{"type":"max_duration_warning","seconds_left":120}""")

        // Тогда: за 120 с до предела.
        assertEquals(CallSignal.Warning("max_duration_warning", 120), limit)
    }

    /** `mode` старого сервера, `pong`, неизвестные типы и мусор — не сигналы. */
    @Test
    fun unknownAndGarbageAreIgnored() {
        // Тогда: разбор ничего не бросает и возвращает null.
        assertNull(CallSignalParser.parse("""{"type":"mode","on":true}"""))
        assertNull(CallSignalParser.parse("""{"type":"pong"}"""))
        assertNull(CallSignalParser.parse("""{"type":"future_thing","x":1}"""))
        assertNull(CallSignalParser.parse("not json"))
        assertNull(CallSignalParser.parse("[1,2]"))
        assertFalse(CallSignalParser.state("{}")?.isOver ?: true)
    }

    /** Ошибка реле несёт код. */
    @Test
    fun errorCarriesCode() {
        // Когда: пришла ошибка.
        val error = CallSignalParser.parse("""{"type":"error","code":"rate_limited"}""")

        // Тогда: с кодом.
        assertEquals(CallSignal.Error("rate_limited"), error)
    }
}
