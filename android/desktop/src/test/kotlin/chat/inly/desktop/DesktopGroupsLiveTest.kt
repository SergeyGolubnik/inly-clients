package chat.inly.desktop

import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.core.util.DefaultDispatcherProvider
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.ServicesConfig
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.desktop.DesktopGraph
import chat.inly.messenger.services.groups.GroupFailure
import chat.inly.messenger.services.groups.GroupJoin
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.groups.GroupsService
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Группы против живого сервера (C-0051, сценарий F24 С1–С4): А — владелец с привязанным десктопом, Б — контакт А,
 * В — не контакт, вступает по ссылке с одобрением. Настоящее шифрование и сервер, «телефоны» — граф с платформой android.
 * Запуск: `INLY_TEST_SERVER=http://127.0.0.1:8799 ./gradlew :desktop:test --tests '*GroupsLive*'` (сервер с
 * MESSAGES_ENABLED, E2E_ENABLED, GROUPS_ENABLED); без переменной пропускается.
 */
class DesktopGroupsLiveTest {
    private val server: String? = System.getenv("INLY_TEST_SERVER")

    private fun graph(scope: CoroutineScope, prefix: String, platform: String = "android", name: String? = null) =
        DesktopGraph(
            ServicesConfig(
                dispatchers = DefaultDispatcherProvider(main = Dispatchers.Default),
                clock = object : Clock { override fun nowNanos() = System.nanoTime() },
                scope = scope,
                backendUrl = server!!,
            ),
            dataDir = Files.createTempDirectory(prefix).toFile(),
            platform = platform,
        ).also { g -> name?.let { g.communicationPrefs.setDisplayName(it) } }

    private val DesktopGraph.groups: GroupsService get() = chat.groups ?: error("нет групп в графе")

    private fun <T> GroupResult<T>.done(what: String): T = (this as? GroupResult.Done)?.value ?: error("$what: $this")

    /** Ждёт в чате [key] у [g] сообщение, подходящее под [match]. */
    private suspend fun await(g: DesktopGraph, key: String, what: String, match: (ChatMessage) -> Boolean): ChatMessage =
        withTimeout(30_000) {
            while (true) {
                g.chat.messages.sync()
                g.chat.messages.state.value.chats[key].orEmpty().firstOrNull(match)?.let { return@withTimeout it }
                delay(300)
            }
            @Suppress("UNREACHABLE_CODE") error(what)
        }

    @Suppress("LongMethod") // один сквозной сценарий: части зависят от состояния предыдущих
    @Test fun groupScenarioC1toC4() = runBlocking {
        assumeTrue(server != null)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val a = graph(scope, "grp-a", name = "Аня")
            val b = graph(scope, "grp-b", name = "Боря")
            val v = graph(scope, "grp-v", name = "Вера")
            val desk = graph(scope, "grp-desk", platform = "desktop")
            val invite = a.communication.createInvite() as? CommunicationResult.Done ?: error("приглашение")
            check(b.communication.redeem(invite.value.code) is CommunicationResult.Done) { "redeem" }
            val code = (desk.linkedDevices.linkCode() as? BackendResult.Success)?.value ?: error("код привязки")
            check(a.linkedDevices.link(code.code) is BackendResult.Success) { "привязка" }
            for (g in listOf(a, b, v, desk)) {
                g.communication.refresh()
                g.chat.messages.activate()
            }
            val bOnA = a.communication.state.value.contacts.single().id

            // С1 · создание и переписка: имена отправителей, десктоп А видит то же, реакции по участникам.
            val gid = a.groups.create("Семья", listOf(bOnA)).done("создание")
            val key = GroupChat.key(gid)
            a.groups.setJoinApproval(gid, true).done("одобрение")
            for (g in listOf(b, desk)) g.groups.refresh().done("список")
            assertEquals("Семья", b.groups.groups.value.single().group.title)
            assertEquals(GroupRole.OWNER, desk.groups.groups.value.single().group.myRole)
            val aMember = a.groups.groups.value.single().group.myMemberId
            val bMember = b.groups.groups.value.single().group.myMemberId

            check(a.chat.messages.send("всем привет", key) == null) { "отправка А" }
            val atB = await(b, key, "у Б нет сообщения А") { it.text == "всем привет" }
            assertEquals("Аня", atB.senderName)
            assertEquals(aMember, atB.senderMemberId)
            await(desk, key, "у десктопа А нет своего сообщения") { it.text == "всем привет" && it.outgoing }
            check(b.chat.messages.send("и вам", key) == null) { "отправка Б" }
            assertEquals("Боря", await(a, key, "у А нет ответа Б") { it.text == "и вам" }.senderName)
            assertEquals("Боря", await(desk, key, "у десктопа нет ответа Б") { it.text == "и вам" }.senderName)
            b.chat.messages.react(atB.id, key, "👍")
            await(a, key, "реакция Б не дошла") { it.text == "всем привет" && it.memberReactions[bMember] == "👍" }

            // С2 · вступление по ссылке с одобрением: В видит только новые сообщения; отозванная ссылка гаснет.
            val link = a.groups.createInvite(gid).done("ссылка")
            val inviteCode = link.substringAfterLast("/")
            assertTrue(v.groups.preview(inviteCode).done("превью").joinApproval)
            assertTrue(v.groups.join(inviteCode).done("вступление") is GroupJoin.Pending)
            val request = a.groups.requests(gid).done("заявки").single()
            a.groups.decide(gid, request.id, approve = true).done("одобрить")
            v.groups.refresh().done("список В")
            val vMember = v.groups.groups.value.single().group.myMemberId
            check(a.chat.messages.send("после вступления", key) == null) { "отправка после вступления" }
            assertEquals("Аня", await(v, key, "В не получила новое") { it.text == "после вступления" }.senderName)
            assertFalse(v.chat.messages.state.value.chats[key].orEmpty().any { it.text == "всем привет" })
            a.groups.revokeInvite(gid).done("отзыв")
            assertEquals(GroupResult.Failed(GroupFailure.INVITE_INVALID), b.groups.preview(inviteCode))

            // С4 · жалоба В на сообщение Б → А видит копию текста → «Удалить у всех».
            check(b.chat.messages.send("плохое сообщение", key) == null) { "отправка Б" }
            val bad = await(v, key, "В не получила сообщение Б") { it.text == "плохое сообщение" }
            v.groups.report(gid, bad.id, bad.text, "abuse").done("жалоба")
            val report = a.groups.reports(gid).done("жалобы").single()
            assertEquals("плохое сообщение", report.text)
            assertEquals(vMember, report.reporterMemberId)
            a.groups.resolve(gid, report.id, "delete").done("разбор")
            await(b, key, "у Б не удалено") { it.id == bad.id && it.deleted }
            await(v, key, "у В не удалено") { it.id == bad.id && it.deleted }

            // С3 · роли: Б — админ, удаляет В; снять владельца не может; владелец не выходит без передачи.
            a.groups.setRole(gid, bMember, GroupRole.ADMIN).done("админ")
            b.groups.refresh(gid).done("обновить Б")
            assertEquals(GroupRole.ADMIN, b.groups.groups.value.single().group.myRole)
            b.groups.removeMember(gid, vMember).done("удалить В")
            v.groups.refresh(gid)
            assertTrue(v.groups.groups.value.isEmpty())
            assertEquals(GroupResult.Failed(GroupFailure.FORBIDDEN), b.groups.removeMember(gid, aMember))
            assertEquals(GroupResult.Failed(GroupFailure.OWNER_MUST_TRANSFER), a.groups.leave(gid))
        } finally {
            scope.cancel()
        }
    }
}
