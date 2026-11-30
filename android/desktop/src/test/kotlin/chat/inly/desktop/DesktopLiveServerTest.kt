package chat.inly.desktop

import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.core.util.DefaultDispatcherProvider
import chat.inly.messenger.services.ServicesConfig
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.desktop.DesktopGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.nio.file.Files

/**
 * F01/F03/F04 на десктопе против живого сервера (C-0027 Ф2): два десктопа, приглашение, текст.
 * Запуск: `INLY_TEST_SERVER=http://127.0.0.1:8799 ./gradlew :desktop:test`; без переменной пропускается.
 */
class DesktopLiveServerTest {
    private val server: String? = System.getenv("INLY_TEST_SERVER")

    private fun graph(scope: CoroutineScope) = DesktopGraph(
        ServicesConfig(
            dispatchers = DefaultDispatcherProvider(main = Dispatchers.Default),
            clock = object : Clock { override fun nowNanos() = System.nanoTime() },
            scope = scope,
            backendUrl = server!!,
        ),
        dataDir = Files.createTempDirectory("inly-desktop").toFile(),
    )

    @Test fun inviteAndText() = runBlocking {
        assumeTrue(server != null)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val a = graph(scope)
            val b = graph(scope)
            val invite = a.communication.createInvite().let { it as? CommunicationResult.Done ?: error("приглашение: $it (лимит /v1/links — 30 в минуту с IP)") }
            val redeemed = b.communication.redeem(invite.value.code)
            assert(redeemed is CommunicationResult.Done) { "redeem: $redeemed" }
            a.communication.refresh()
            b.communication.refresh()
            val bId = a.communication.state.value.contacts.single().id
            val aId = b.communication.state.value.contacts.single().id
            b.chat.messages.activate()
            assertNull(a.chat.messages.send("привет с десктопа", bId))
            val got = withTimeout(15_000) {
                while (true) {
                    b.chat.messages.sync()
                    b.chat.messages.state.value.chats[aId]?.firstOrNull { !it.outgoing }?.let { return@withTimeout it }
                    delay(300)
                }
                @Suppress("UNREACHABLE_CODE") error("unreachable")
            }
            assertEquals("привет с десктопа", got.text)
        } finally {
            scope.cancel()
        }
    }
}
