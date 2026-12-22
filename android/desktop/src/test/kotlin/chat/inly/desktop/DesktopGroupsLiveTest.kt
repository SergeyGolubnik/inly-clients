package chat.inly.desktop

import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.core.util.DefaultDispatcherProvider
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.ShoppingList
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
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
import kotlinx.coroutines.flow.first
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

    private suspend fun graph(scope: CoroutineScope, prefix: String, platform: String = "android", name: String? = null) =
        DesktopGraph(
            ServicesConfig(
                dispatchers = DefaultDispatcherProvider(main = Dispatchers.Default),
                clock = object : Clock { override fun nowNanos() = System.nanoTime() },
                scope = scope,
                backendUrl = server!!,
            ),
            dataDir = Files.createTempDirectory(prefix).toFile(),
            platform = platform,
        ).also { g ->
            // Иначе начальное чтение DataStore может вернуть пустое имя поверх только что заданного.
            withTimeout(5_000) {
                g.communicationPrefs.prefs.first { it.isLoaded }
                g.chat.preferences.prefs.first { it.isLoaded }
            }
            name?.let { g.communicationPrefs.setDisplayName(it) }
        }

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

    /** F32. Одноразовый сервер на loopback и ShoppingInteropTests на отдельном симуляторе iOS. */
    @Test fun shoppingWithIOS() = runBlocking {
        assumeTrue(server == "http://127.0.0.1:18831" && System.getenv("INLY_SHOPPING_IOS") == "1")
        // Изолированное время жизни клиентов.
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        // Код одноразовой группы передаётся только в памяти на этой машине.
        val bridge = HttpServer.create(InetSocketAddress("127.0.0.1", 18832), 0)
        try {
            // Профиль Android с отдельным хранилищем.
            val phone = graph(scope, "f32-phone")
            // Связанный профиль десктопа.
            val desk = graph(scope, "f32-desktop", platform = "desktop")
            // Одноразовая привязка.
            val link = (desk.linkedDevices.linkCode() as BackendResult.Success).value
            check(phone.linkedDevices.link(link.code) is BackendResult.Success)
            for (g in listOf(phone, desk)) {
                g.communication.refresh()
                g.chat.messages.activate()
            }
            // Группа для этой проверки.
            val gid = phone.groups.create("F32", emptyList()).done("создание")
            // Ключ локальной истории.
            val key = GroupChat.key(gid)
            phone.groups.setJoinApproval(gid, false).done("без одобрения")
            desk.groups.refresh().done("группы")
            // Ссылка действует до входа симулятора.
            val code = phone.groups.createInvite(gid).done("ссылка").substringAfterLast("/").toByteArray()
            bridge.createContext("/f32") { request ->
                request.sendResponseHeaders(200, code.size.toLong())
                request.responseBody.use { it.write(code) }
            }
            bridge.start()
            withTimeout(180_000) {
                while (phone.groups.groups.value.first { it.group.id == gid }.members.size < 2) {
                    delay(800)
                    phone.groups.refresh(gid)
                }
            }
            phone.groups.revokeInvite(gid).done("отзыв")
            desk.groups.refresh(gid)
            for (g in listOf(phone, desk)) {
                await(g, key, "добавление iOS") { it.shop?.name == "Tea" }
            }
            fun list(g: DesktopGraph) = ShoppingList.from(g.chat.messages.state.value.messages(key))
            // Позиция с iOS.
            val first = list(phone).items.single()
            check(phone.chat.messages.changeShopping(key, first.check(true)) == null)
            await(desk, key, "копия своей отметки") { it.outgoing && it.shop?.bought == true }
            for (g in listOf(phone, desk)) {
                await(g, key, "переименование iOS") { it.shop?.name == "Green tea" }
                assertTrue(list(g).items.single().bought)
                assertEquals(0, g.chat.messages.state.value.unread(key))
            }
            check(desk.chat.messages.changeShopping(key, list(desk).items.single().remove()) == null)
            await(phone, key, "удаление с десктопа") { it.outgoing && it.shop?.removed == true }
            assertTrue(list(phone).items.isEmpty() && list(desk).items.isEmpty())
        } finally {
            bridge.stop(0)
            scope.cancel()
        }
    }

    /** F33. iOS пишет в личный чат, Android и его связанный десктоп отвечают в группе. */
    @Test fun arrivalWithIOS() = runBlocking {
        assumeTrue(server == "http://127.0.0.1:18833" && System.getenv("INLY_ARRIVAL_IOS") == "1")
        // Отдельные профили и локальная передача кода без записи в журнал.
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val bridge = HttpServer.create(InetSocketAddress("127.0.0.1", 18834), 0)
        try {
            // Два устройства одной тестовой учётной записи.
            val phone = graph(scope, "f33-phone")
            val desk = graph(scope, "f33-desktop", platform = "desktop")
            val link = (desk.linkedDevices.linkCode() as BackendResult.Success).value
            check(phone.linkedDevices.link(link.code) is BackendResult.Success)
            for (g in listOf(phone, desk)) {
                g.communication.refresh()
                // Опубликовать оба комплекта ключей до выдачи приглашения.
                g.chat.messages.sync()
                g.chat.messages.activate()
            }
            // Визитка для добавления iOS в контакты.
            val invite = phone.communication.createInvite() as? CommunicationResult.Done ?: error("приглашение")
            val code = invite.value.code.toByteArray()
            bridge.createContext("/f33") { request ->
                request.sendResponseHeaders(200, code.size.toLong())
                request.responseBody.use { it.write(code) }
            }
            bridge.start()
            withTimeout(180_000) {
                while (phone.communication.state.value.contacts.isEmpty()) {
                    delay(800)
                    phone.communication.refresh()
                }
            }
            bridge.removeContext("/f33")
            check(phone.communication.revokeInvite(invite.value.code) is CommunicationResult.Done)
            desk.communication.refresh()
            // Участник iOS отправил личное сообщение. Дождаться расшифровки на обоих устройствах.
            val contact = phone.communication.state.value.contacts.single().id
            val stamp = Regex("""Я дома · \d{4}-\d{2}-\d{2} \d{2}:\d{2}""")
            for (g in listOf(phone, desk)) {
                // Совпадение текста возможно только после расшифровки.
                val received = await(g, contact, "фраза iOS") { !it.outgoing && stamp.matches(it.text.orEmpty()) }
                assertFalse(received.arrival)
            }
            phone.chat.messages.openChat(contact)
            arrivalReplies(phone, desk, contact)
        } finally {
            bridge.stop(0)
            scope.cancel()
        }
    }

    /** Ответы в обычной группе с проверкой копий, черновиков и обеих квитанций. */
    private suspend fun arrivalReplies(phone: DesktopGraph, desk: DesktopGraph, contact: String) {
        // Участник iOS увидит новую группу при обновлении каталога.
        val group = phone.groups.create("F33", listOf(contact)).done("создание группы")
        val key = GroupChat.key(group)
        desk.groups.refresh().done("группа на десктопе")
        for ((sender, phrase) in listOf(phone to "Я доехал", desk to "Ich bin angekommen")) {
            sender.chat.preferences.setDraft(key, "draft")
            // Не выводим текст сообщений или идентификаторы даже при ошибке.
            val failure = sender.chat.messages.sendArrival(phrase, key)
            check(failure == null) { "F33: phone=${sender === phone}, failure=$failure" }
            assertEquals("draft", sender.chat.preferences.prefs.value.drafts[key])
            // Квитанции не должны стирать тело и локальную пометку у отправителя.
            val sent = await(sender, key, "прочитано iOS") {
                it.outgoing && it.text?.startsWith("$phrase · ") == true && it.readAt != null && it.deliveredAt != null
            }
            assertTrue(sent.arrival)
            // У второго устройства своя копия того же сообщения без локальной пометки.
            val mirror = if (sender === phone) desk else phone
            val copy = await(mirror, key, "копия своей фразы") { it.id == sent.id && it.outgoing && it.text == sent.text }
            assertFalse(copy.arrival)
        }
        for (g in listOf(phone, desk)) {
            assertEquals(1, g.chat.messages.state.value.messages(contact).size)
            assertEquals(2, g.chat.messages.state.value.messages(key).size)
        }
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

            // Простой режим на телефоне не должен включаться на связанном устройстве.
            a.chat.preferences.setSimpleMode(true)
            a.chat.preferences.setFavorite(bOnA, true)
            withTimeout(5_000) {
                a.chat.preferences.prefs.first { it.simpleMode && it.favorites == listOf(bOnA) }
            }

            // С1 · создание и переписка: имена отправителей, десктоп А видит то же, реакции по участникам.
            val gid = a.groups.create("Семья", listOf(bOnA)).done("создание")
            val key = GroupChat.key(gid)
            a.groups.setJoinApproval(gid, true).done("одобрение")
            for (g in listOf(b, desk)) g.groups.refresh().done("список")
            assertEquals("Семья", b.groups.groups.value.single().group.title)
            assertEquals(GroupRole.OWNER, desk.groups.groups.value.single().group.myRole)
            val aMember = a.groups.groups.value.single().group.myMemberId
            val bMember = b.groups.groups.value.single().group.myMemberId

            // F34. На компьютере отдельно выбрана группа. Включение не подменяет чаты на телефоне.
            assertFalse(desk.chat.preferences.prefs.value.simpleMode)
            desk.chat.preferences.setSimpleMode(true)
            desk.chat.preferences.setFavorite(key, true)
            withTimeout(5_000) {
                desk.chat.preferences.prefs.first { it.simpleMode && it.favorites == listOf(key) }
            }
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

            // Переписка одинакова, а карточки на каждом устройстве свои.
            assertEquals(listOf(bOnA), a.chat.preferences.prefs.value.favorites)
            assertEquals(listOf(key), desk.chat.preferences.prefs.value.favorites)
            assertTrue(b.chat.preferences.prefs.value.favorites.isEmpty())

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
