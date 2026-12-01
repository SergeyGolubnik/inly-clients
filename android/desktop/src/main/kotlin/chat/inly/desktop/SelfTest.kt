// Самопроверки десктопа без окна (C-0062, ERR-0077): запуск собранного .app с JAVA_TOOL_OPTIONS из терминала.
// -Dinly.selfTest=invite — ссылка приглашения; =contacts — id контактов; =send:<contactId>:<текст> — отправить сообщение.
// Запускать, когда окно Inly закрыто: граф пишет в ту же папку данных.
package chat.inly.desktop

import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.core.util.DefaultDispatcherProvider
import chat.inly.messenger.services.ServicesConfig
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.desktop.DesktopGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

/** Выполнить самопроверку [mode] и напечатать итог строкой `SELFTEST …`. */
internal fun runSelfTest(mode: String, server: String) = runBlocking {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val graph = DesktopGraph(
        ServicesConfig(
            DefaultDispatcherProvider(),
            object : Clock { override fun nowNanos() = System.nanoTime() },
            scope,
            backendUrl = server,
        ),
    )
    println("SELFTEST link=${graph.checkLink()}")
    graph.communication.refresh()
    graph.chat.messages.activate()
    delay(SETTLE_MILLIS)
    when {
        mode == "invite" -> {
            val result = graph.communication.createInvite()
            println("SELFTEST invite=${(result as? CommunicationResult.Done)?.value?.url ?: result}")
        }
        mode == "contacts" -> graph.communication.state.value.contacts.forEach { c ->
            val last = graph.chat.messages.state.value.messages(c.id).lastOrNull()
            println("SELFTEST contact=${c.id} last=${last?.text?.take(PREVIEW)}")
        }
        mode.startsWith("send:") -> {
            val (_, id, text) = mode.split(":", limit = 3)
            println("SELFTEST send=${graph.chat.messages.send(text, id)}")
            delay(SETTLE_MILLIS)
        }
    }
    scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
}

private const val SETTLE_MILLIS = 6_000L
private const val PREVIEW = 30
