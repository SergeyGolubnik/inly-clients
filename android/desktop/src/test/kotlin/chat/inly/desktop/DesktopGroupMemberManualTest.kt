package chat.inly.desktop

import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.core.util.DefaultDispatcherProvider
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.services.ServicesConfig
import chat.inly.messenger.services.desktop.DesktopGraph
import chat.inly.messenger.services.groups.GroupResult
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Участник группы «вручную» для живой проверки экранов F24 (C-0051) на эмуляторе и симуляторе: служебный клиент
 * (граф с платформой android) вступает по ссылке и пишет в группу. Данные — в `INLY_MEMBER_DIR`, между шагами живут.
 * Шаги (`INLY_STEP`): `join` — вступить по коду `INLY_GROUP_CODE`; `talk` — написать `INLY_TEXT` (если задан),
 * пожаловаться на сообщение с текстом `INLY_REPORT` (если задан) и напечатать ленту группы; `INLY_MENTION` —
 * member_id упомянутого в `INLY_TEXT` (C-0052).
 * Запуск: `INLY_TEST_SERVER=https://inly.chat INLY_MEMBER_DIR=… INLY_STEP=join INLY_GROUP_CODE=… ./gradlew :desktop:test
 * --tests '*GroupMemberManual*'`; без переменных пропускается.
 */
class DesktopGroupMemberManualTest {
    private val server: String? = System.getenv("INLY_TEST_SERVER")
    private val dir: String? = System.getenv("INLY_MEMBER_DIR")
    private val step: String? = System.getenv("INLY_STEP")

    @Test fun member(): Unit = runBlocking {
        assumeTrue(server != null && dir != null && step != null)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val g = DesktopGraph(
                ServicesConfig(
                    dispatchers = DefaultDispatcherProvider(main = Dispatchers.Default),
                    clock = object : Clock { override fun nowNanos() = System.nanoTime() },
                    scope = scope,
                    backendUrl = server!!,
                ),
                dataDir = File(dir!!).apply { mkdirs() },
                platform = "android",
            )
            g.communicationPrefs.setDisplayName("Vera")
            val groups = g.chat.groups ?: error("нет групп")
            g.communication.refresh()
            g.chat.messages.activate()
            when (step) {
                "join" -> println("JOIN: ${groups.join(System.getenv("INLY_GROUP_CODE").orEmpty())}")
                // Своя группа без одобрения и ссылка на неё (C-0052): телефон вступает по ссылке.
                "create" -> {
                    val id = (groups.create(System.getenv("INLY_TITLE") ?: "Mentions", emptyList()) as GroupResult.Done).value
                    println("APPROVAL: ${groups.setJoinApproval(id, false)}")
                    println("INVITE: ${groups.createInvite(id)}")
                }
                else -> {
                    println("REFRESH: ${groups.refresh()}")
                    val entry = groups.groups.value.firstOrNull() ?: error("Вера не в группе")
                    val key = GroupChat.key(entry.group.id)
                    // Упоминание (C-0052): `INLY_MENTION` — member_id; отрезок — первое «@…» до пробела в тексте.
                    val mentionOf = { text: String ->
                        val at = text.indexOf('@')
                        val end = text.indexOf(' ', at).let { if (it < 0) text.length else it }
                        System.getenv("INLY_MENTION")?.takeIf { at >= 0 }
                            ?.let { listOf(ChatMention(it, at, end - at)) }.orEmpty()
                    }
                    println("MEMBERS: ${entry.members.joinToString { "${it.memberId} me=${it.me}" }}")
                    System.getenv("INLY_TEXT")?.let { println("SEND: ${g.chat.messages.send(it, key, mentions = mentionOf(it))}") }
                    repeat(3) { g.chat.messages.sync(); delay(700) }
                    val feed = g.chat.messages.state.value.chats[key].orEmpty()
                    feed.forEach { println("MSG ${it.senderName ?: "я"}: ${it.text} deleted=${it.deleted} mentions=${it.mentions}") }
                    System.getenv("INLY_REPORT")?.let { text ->
                        val target = feed.first { it.text == text }
                        val result = groups.report(entry.group.id, target.id, target.text, "abuse")
                        println("REPORT: ${result is GroupResult.Done} $result")
                    }
                }
            }
        } finally {
            scope.cancel()
        }
    }
}
