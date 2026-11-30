package chat.inly.desktop

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.core.logging.LogSink
import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.core.util.DefaultDispatcherProvider
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.services.ServicesConfig
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.desktop.DesktopGraph
import dev.onvoid.webrtc.media.audio.HeadlessAudioDeviceModule
import java.io.File
import java.nio.file.Files
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Ручная проверка входящего на десктопе (C-0027 Ф7): десктоп создаёт приглашение (адрес — в INLY_INVITE_FILE),
 * телефон принимает его и звонит; десктоп отвечает тем же путём, что кнопка «Ответить» (`answerIncoming`),
 * ждёт ICE, держит разговор 20 с. Итог — `<файл>.ok` (audio/video), журнал — `<файл>.log`.
 */
class DesktopIncomingManualTest {
    @Test fun phoneCallsDesktop() = runBlocking {
        val server = System.getenv("INLY_TEST_SERVER")
        val out = System.getenv("INLY_INVITE_FILE")
        assumeTrue(server != null && out != null)
        val log = mutableListOf<String>()
        val sink = LogSink { synchronized(log) { log += it } }
        AppLog.install(sink)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val a = DesktopGraph(
                ServicesConfig(DefaultDispatcherProvider(), object : Clock { override fun nowNanos() = System.nanoTime() }, scope, backendUrl = server!!),
                dataDir = Files.createTempDirectory("inly-in").toFile(),
                audioModule = { HeadlessAudioDeviceModule() },
            )
            val invite = a.communication.createInvite() as? CommunicationResult.Done ?: error("приглашение не создано")
            File(out!!).writeText(invite.value.url)
            withTimeout(180_000) { while (a.communication.state.value.contacts.isEmpty()) { delay(3_000); a.communication.refresh() } }
            a.chat.messages.activate()
            File("$out.contact").writeText("ok")
            withTimeout(240_000) { while (a.calls.state.value.phase != CallPhase.Incoming) delay(200) }
            val video = a.calls.state.value.incoming?.video == true
            check(a.calls.answerIncoming()) { "ответ не принят" }
            withTimeout(30_000) { while (a.calls.state.value.phase != CallPhase.Active) delay(200) }
            withTimeout(30_000) { while (synchronized(log) { log.none { it.contains("ICE соединён") } }) delay(200) }
            delay(20_000)
            val ended = a.calls.state.value.phase is CallPhase.Ended
            File("$out.ok").writeText(if (video) "video" else "audio" + if (ended) " (оборвался)" else "")
            a.calls.hangUp()
            // Вторая часть (INLY_CALL_BACK): десктоп звонит телефону, телефон отвечает и кладёт трубку сам.
            if (System.getenv("INLY_CALL_BACK") != null) {
                withTimeout(15_000) { while (a.calls.state.value.phase !is CallPhase.Ended) delay(200) }
                delay(3_000)
                val peer = a.communication.state.value.contacts.single().id
                a.calls.call(CallRequest(target = CallTarget.Contact(peer), clientId = UUID.randomUUID().toString(), video = true))
                File("$out.back").writeText("calling")
                withTimeout(60_000) { while (a.calls.state.value.phase != CallPhase.Active) delay(200) }
                File("$out.back").writeText("active")
                withTimeout(120_000) { while (a.calls.state.value.phase !is CallPhase.Ended) delay(200) }
                File("$out.back").writeText("ended ${a.calls.state.value.phase}")
            }
        } finally {
            synchronized(log) { File("$out.log").writeText(log.joinToString("\n")) }
            AppLog.remove(sink)
            scope.cancel()
        }
    }
}
