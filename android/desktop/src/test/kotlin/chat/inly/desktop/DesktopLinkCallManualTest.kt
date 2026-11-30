package chat.inly.desktop

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.core.logging.LogSink
import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.core.util.DefaultDispatcherProvider
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.services.ServicesConfig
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
 * Ручная проверка звонка по ссылке (C-0027 Ф5): десктоп создаёт ссылку-звонок, адрес пишется в INLY_LINK_FILE,
 * человек (или агент в браузере) открывает её и подключается; тест ждёт ICE и разговор. Только с INLY_LINK_FILE.
 */
class DesktopLinkCallManualTest {
    @Test fun browserGuestConnects() = runBlocking {
        val server = System.getenv("INLY_TEST_SERVER")
        val out = System.getenv("INLY_LINK_FILE")
        assumeTrue(server != null && out != null)
        val log = mutableListOf<String>()
        val sink = LogSink { synchronized(log) { log += it } }
        AppLog.install(sink)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val a = DesktopGraph(
                ServicesConfig(DefaultDispatcherProvider(), object : Clock { override fun nowNanos() = System.nanoTime() }, scope, backendUrl = server!!),
                dataDir = Files.createTempDirectory("inly-link").toFile(),
                audioModule = { HeadlessAudioDeviceModule() },
            )
            a.calls.call(CallRequest(target = CallTarget.Link(), clientId = UUID.randomUUID().toString(), label = "Десктоп"))
            val url = withTimeout(10_000) { while (a.calls.state.value.linkUrl == null) delay(100); a.calls.state.value.linkUrl!! }
            File(out!!).writeText(url)
            withTimeout(170_000) { while (a.calls.state.value.phase != CallPhase.Active) delay(200) }
            withTimeout(30_000) { while (synchronized(log) { log.none { it.contains("ICE соединён") } }) delay(200) }
            File("$out.ok").writeText("active+ice")
            delay(3_000)
            a.calls.hangUp()
        } finally {
            synchronized(log) { File("$out.log").writeText(log.joinToString("\n")) }
            AppLog.remove(sink)
            scope.cancel()
        }
    }
}
