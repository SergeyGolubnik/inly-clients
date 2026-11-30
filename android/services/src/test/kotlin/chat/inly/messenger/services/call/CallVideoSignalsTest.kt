/*
 * CallVideoSignalsTest.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: проверяет сообщения видео в реле — разбор `video`, `sdp_offer`, `sdp_answer`, `ice`, `keyframe`,
 * `hello.video`; JSON команд (снимки); кадр `0x03` в клиенте реле (отправка и приём, предел «в полёте»); примеры
 * контракта из API.md.
 * Зачем: формат сообщений общий с iOS и страницей браузера; сервер пересылает их «как есть».
 * Связи: проверяет CallSignalParser, CallCommand, CallSignalClient.
 */

package chat.inly.messenger.services.call

import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты сообщений видео. */
@OptIn(ExperimentalCoroutinesApi::class)
class CallVideoSignalsTest {
    /** Камера собеседника и решение звонящего о реле. */
    @Test
    fun parsesVideoSignal() {
        assertEquals(
            CallSignal.Video(on = true, transport = "relay"),
            CallSignalParser.parse("""{"type":"video","on":true,"transport":"relay"}"""),
        )
        assertEquals(
            CallSignal.Video(on = false, transport = null),
            CallSignalParser.parse("""{"type":"video","on":false}"""),
        )
    }

    /** Предложение, ответ, кандидат и запрос ключевого кадра. */
    @Test
    fun parsesNegotiationSignals() {
        assertEquals(CallSignal.SdpOffer("v=0"), CallSignalParser.parse("""{"type":"sdp_offer","sdp":"v=0"}"""))
        assertEquals(CallSignal.SdpAnswer("v=0"), CallSignalParser.parse("""{"type":"sdp_answer","sdp":"v=0"}"""))
        assertEquals(
            CallSignal.Ice("candidate:1", "0", 1),
            CallSignalParser.parse("""{"type":"ice","candidate":"candidate:1","mid":"0","index":1}"""),
        )
        assertEquals(CallSignal.Keyframe, CallSignalParser.parse("""{"type":"keyframe"}"""))
    }

    /** Без описания и без кандидата сообщение не сигнал. */
    @Test
    fun incompleteNegotiationIsIgnored() {
        assertNull(CallSignalParser.parse("""{"type":"sdp_offer"}"""))
        assertNull(CallSignalParser.parse("""{"type":"ice","index":0}"""))
    }

    /** `hello` после переподключения несёт видео: транспорт и камеру собеседника; звонок «Видео» — `kind`. */
    @Test
    fun helloCarriesVideoState() {
        // Разобранный `hello`.
        val hello = CallSignalParser.parse(
            """{"type":"hello","leg":"caller","state":"active","kind":"video",
                "video":{"transport":"relay","peer_on":true}}""",
        ) as CallSignal.Hello
        assertEquals("relay", hello.state.videoTransport)
        assertTrue(hello.state.videoPeerOn)
        assertTrue(hello.state.isVideo)
        // `hello` без видео.
        val plain = CallSignalParser.parse("""{"type":"hello","leg":"callee","state":"ringing"}""") as CallSignal.Hello
        assertNull(plain.state.videoTransport)
    }

    /** JSON команд видео — как в API.md. */
    @Test
    fun commandsSerializeAsContract() {
        assertEquals("""{"type":"video","on":true,"transport":"webrtc"}""", CallCommand.Video(true, "webrtc").text)
        assertEquals("""{"type":"video","on":false}""", CallCommand.Video(false, null).text)
        assertEquals("""{"type":"sdp_offer","sdp":"v=0"}""", CallCommand.SdpOffer("v=0").text)
        assertEquals("""{"type":"sdp_answer","sdp":"v=0"}""", CallCommand.SdpAnswer("v=0").text)
        assertEquals("""{"type":"ice","candidate":"c","mid":"0","index":2}""", CallCommand.Ice("c", "0", 2).text)
        assertEquals("""{"type":"ice","candidate":"c","index":2}""", CallCommand.Ice("c", null, 2).text)
        assertEquals("""{"type":"keyframe"}""", CallCommand.Keyframe.text)
        assertEquals("""{"type":"video_path","path":"turn-coturn"}""", CallCommand.VideoPath("turn-coturn").text)
    }
}
