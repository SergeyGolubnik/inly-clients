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
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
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
 * F12 на десктопе (C-0027 Ф4): звонок десктоп → десктоп через живой сервер; входящий — кадром канала `call`,
 * голос — WebRTC (webrtc-java, безголовый звук). Запуск: `INLY_TEST_SERVER=http://127.0.0.1:8799 ./gradlew :desktop:test`.
 */
class DesktopCallLiveTest {
    private val server: String? = System.getenv("INLY_TEST_SERVER")

    private fun graph(scope: CoroutineScope) = DesktopGraph(
        ServicesConfig(
            dispatchers = DefaultDispatcherProvider(),
            clock = object : Clock { override fun nowNanos() = System.nanoTime() },
            scope = scope,
            backendUrl = server!!,
        ),
        dataDir = Files.createTempDirectory("inly-call").toFile(),
        audioModule = { HeadlessAudioDeviceModule() },
    )

    @Test fun audioCallConnects() = runBlocking {
        assumeTrue(server != null)
        val log = CopyOnWriteArrayList<String>()
        val sink = object : LogSink { override fun write(message: String) { log += message } }
        AppLog.install(sink)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val a = graph(scope)
            val b = graph(scope)
            val invite = a.communication.createInvite().let { it as? CommunicationResult.Done ?: error("приглашение: $it (лимит /v1/links — 30 в минуту с IP)") }
            check(b.communication.redeem(invite.value.code) is CommunicationResult.Done)
            a.communication.refresh()
            val bId = a.communication.state.value.contacts.single().id
            b.communication.refresh()
            b.chat.messages.activate() // канал устройства B открыт — по нему придёт звонок
            delay(1500)
            a.calls.call(CallRequest(target = CallTarget.Contact(bId), clientId = UUID.randomUUID().toString()))
            withTimeout(15_000) { while (b.calls.state.value.phase != CallPhase.Incoming) delay(100) }
            check(b.calls.answerIncoming()) { "ответ не принят" }
            withTimeout(20_000) {
                while (a.calls.state.value.phase != CallPhase.Active || b.calls.state.value.phase != CallPhase.Active) delay(100)
            }
            // ICE соединился: движок пишет путь медиа в журнал.
            withTimeout(20_000) { while (log.none { it.contains("ICE соединён") }) delay(200) }
            a.calls.hangUp()
            withTimeout(10_000) { while (b.calls.state.value.phase !is CallPhase.Ended) delay(100) }
        } finally {
            println(log.joinToString("\n") { "LOG: $it" })
            AppLog.remove(sink)
            scope.cancel()
        }
    }
}
