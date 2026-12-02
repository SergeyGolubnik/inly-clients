package chat.inly.desktop

import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.core.util.DefaultDispatcherProvider
import chat.inly.messenger.services.ServicesConfig
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.desktop.DesktopGraph
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Самовосстановление E2E против живого сервера (C-0064, ERR-0082): телефон A с привязанным десктопом, телефон B.
 * Десктоп пишет B; хранилище десктопа откатывается (как перенос данных/восстановление копии) — B получает повтор номера
 * сообщения и не может расшифровать. Ждём: B просит переотправить, десктоп отвечает новым сеансом, у B — текст.
 * Запуск: `INLY_TEST_SERVER=http://127.0.0.1:8799 ./gradlew :desktop:test --tests '*SelfHealLive*'` (сервер с
 * E2E_ENABLED=true); без переменной пропускается. «Телефоны» — тот же граф с платформой android.
 */
class DesktopE2eSelfHealLiveTest {
    private val server: String? = System.getenv("INLY_TEST_SERVER")

    private fun graph(scope: CoroutineScope, dir: File, platform: String) = DesktopGraph(
        ServicesConfig(
            dispatchers = DefaultDispatcherProvider(main = Dispatchers.Default),
            clock = object : Clock { override fun nowNanos() = System.nanoTime() },
            scope = scope,
            backendUrl = server!!,
        ),
        dataDir = dir,
        platform = platform,
    )

    /** Ждёт в чате [contact] у [g] чужое сообщение [n] по счёту (с 1) и отдаёт его текст. */
    private suspend fun incoming(g: DesktopGraph, contact: String, n: Int, want: String? = null): String? =
        withTimeout(30_000) {
            while (true) {
                g.chat.messages.sync()
                val got = g.chat.messages.state.value.chats[contact].orEmpty().filter { !it.outgoing }
                val text = got.getOrNull(n - 1)?.text
                if (text != null && (want == null || text == want)) return@withTimeout text
                delay(300)
            }
            @Suppress("UNREACHABLE_CODE") null
        }

    @Test fun rolledBackDesktopStillDelivers() = runBlocking {
        assumeTrue(server != null)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val phoneA = graph(scope, Files.createTempDirectory("heal-a").toFile(), "android")
            val phoneB = graph(scope, Files.createTempDirectory("heal-b").toFile(), "android")
            val deskDir = Files.createTempDirectory("heal-desk").toFile()
            val desk = graph(scope2, deskDir, "desktop")
            val invite = phoneA.communication.createInvite() as? CommunicationResult.Done ?: error("приглашение")
            check(phoneB.communication.redeem(invite.value.code) is CommunicationResult.Done) { "redeem" }
            val code = (desk.linkedDevices.linkCode() as? BackendResult.Success)?.value ?: error("код привязки")
            check(phoneA.linkedDevices.link(code.code) is BackendResult.Success) { "привязка" }
            for (g in listOf(phoneA, phoneB, desk)) {
                g.communication.refresh()
                g.chat.messages.activate()
            }
            val bOnA = phoneA.communication.state.value.contacts.single().id
            val aOnB = phoneB.communication.state.value.contacts.single().id
            withTimeout(15_000) { while (desk.communication.state.value.contacts.isEmpty()) { delay(300); desk.communication.refresh() } }
            val bOnDesk = desk.communication.state.value.contacts.single().id
            assertEquals(bOnA, bOnDesk)

            // B пишет первым (сеансы в обе стороны), десктоп отвечает — всё расшифровано.
            phoneB.chat.messages.send("привет от B", aOnB)
            assertEquals("привет от B", incoming(desk, bOnDesk, 1))
            desk.chat.messages.send("ответ 1", bOnDesk)
            assertEquals("ответ 1", incoming(phoneB, aOnB, 1))

            // Снимок хранилища десктопа, ещё одно сообщение, откат.
            val snapshot = Files.createTempDirectory("heal-snap").toFile()
            deskDir.copyRecursively(snapshot, overwrite = true)
            desk.chat.messages.send("ответ 2", bOnDesk)
            assertEquals("ответ 2", incoming(phoneB, aOnB, 2))
            scope2.cancel()
            delay(500)
            val restored = graph(scope, snapshot, "desktop")
            restored.communication.refresh()
            restored.chat.messages.activate()
            restored.chat.messages.send("ответ 3 после отката", bOnDesk)

            // У B заглушка (повтор номера) → просьба → десктоп отвечает новым сеансом (по кадру sync) → текст.
            // Обычно успевает за одну синхронизацию B, поэтому заглушку тест не ловит — ждёт текст.
            val healed = withTimeout(60_000) {
                while (true) {
                    restored.chat.messages.sync()
                    phoneB.chat.messages.sync()
                    val text = phoneB.chat.messages.state.value.chats[aOnB].orEmpty().filter { !it.outgoing }.getOrNull(2)?.text
                    if (text == "ответ 3 после отката") return@withTimeout text
                    delay(500)
                }
                @Suppress("UNREACHABLE_CODE") null
            }
            assertEquals("ответ 3 после отката", healed)
            // И дальше переписка идёт в обе стороны.
            phoneB.chat.messages.send("после лечения", aOnB)
            assertEquals("после лечения", incoming(restored, bOnDesk, 2, "после лечения"))
        } finally {
            scope.cancel()
            scope2.cancel()
        }
    }
}
