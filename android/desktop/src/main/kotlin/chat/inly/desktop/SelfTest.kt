// Самопроверки десктопа без окна (C-0062, ERR-0077): запуск собранного .app с JAVA_TOOL_OPTIONS из терминала.
// -Dinly.selfTest=invite — ссылка приглашения; =contacts — id контактов; =send:<contactId>:<текст> — отправить сообщение;
// =attach:<contactId>:<путь> — отправить файл (фото по расширению); =call:<contactId>:<video|voice>:<сек> — позвонить,
// продержать звонок и положить трубку; =answer:<сек> — ждать входящий до 60 с, ответить, продержать (C-0062 Ф5).
// Ход звонка печатается строками `SELFTEST call …` при каждой смене фазы, камеры или кадров собеседника.
// Запускать, когда окно Inly закрыто: граф пишет в ту же папку данных.
package chat.inly.desktop

import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.services.call.CallPlacement
import chat.inly.messenger.services.messages.PrepareOutcome
import chat.inly.messenger.core.util.DefaultDispatcherProvider
import chat.inly.messenger.services.ServicesConfig
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.desktop.DesktopGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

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
        mode.startsWith("attach:") -> {
            val (_, id, path) = mode.split(":", limit = 3)
            val photo = path.substringAfterLast('.').lowercase() in setOf("jpg", "jpeg", "png", "heic")
            val prepared = if (photo) graph.chat.preparer.photo(path, hd = false) else graph.chat.preparer.document(path)
            val result = (prepared as? PrepareOutcome.Ready)?.let { graph.chat.messages.sendAttachment(it.attachment, "", id) }
            println("SELFTEST attach=${if (prepared is PrepareOutcome.Ready) result else prepared}")
            delay(SETTLE_MILLIS)
        }
        mode.startsWith("call:") -> {
            val (_, id, kind, seconds) = mode.split(":", limit = 4)
            scope.launch { graph.callLauncher.place(CallPlacement(CallTarget.Contact(id), video = kind == "video")) }
            watchCall(graph, seconds.toLong() * MILLIS)
        }
        mode.startsWith("answer:") -> {
            val seconds = mode.substringAfter(":").toLong()
            val incoming = withTimeoutOrNull(WAIT_INCOMING_MILLIS) {
                graph.calls.state.first { it.phase == CallPhase.Incoming }
            }
            if (incoming == null) {
                println("SELFTEST call=no-incoming")
            } else {
                scope.launch { graph.calls.answerIncoming() }
                watchCall(graph, seconds * MILLIS)
            }
        }
        mode.startsWith("send:") -> {
            val (_, id, text) = mode.split(":", limit = 3)
            println("SELFTEST send=${graph.chat.messages.send(text, id)}")
            delay(SETTLE_MILLIS)
        }
    }
    scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
}

/** Печатать ход звонка [holdMillis] мс, затем положить трубку и дождаться конца. */
private suspend fun watchCall(graph: DesktopGraph, holdMillis: Long) = coroutineScope {
    val printer = launch {
        graph.calls.state
            .map { s -> "phase=${s.phase} cam=${s.video.cameraOn} peerCam=${s.video.peerCameraOn} peerVideo=${s.video.hasPeerVideo} failure=${s.failure}" }
            .distinctUntilChanged()
            .collect { line -> println("SELFTEST call $line") }
    }
    delay(holdMillis)
    graph.calls.hangUp()
    delay(SETTLE_MILLIS / 2)
    printer.cancel()
}

private const val MILLIS = 1_000L
private const val WAIT_INCOMING_MILLIS = 60_000L
private const val SETTLE_MILLIS = 6_000L
private const val PREVIEW = 30
