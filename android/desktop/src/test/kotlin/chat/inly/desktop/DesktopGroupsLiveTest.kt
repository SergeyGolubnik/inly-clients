package chat.inly.desktop

import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.core.util.DefaultDispatcherProvider
import chat.inly.messenger.models.albums.AlbumChange
import chat.inly.messenger.models.albums.GroupAlbums
import chat.inly.messenger.models.calendar.BirthDate
import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.calendar.GroupCalendar
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.models.messages.ShoppingList
import chat.inly.messenger.models.messages.SosKind
import chat.inly.messenger.models.messages.SosMark
import chat.inly.messenger.services.ServicesConfig
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.desktop.DesktopGraph
import chat.inly.messenger.services.groups.GroupFailure
import chat.inly.messenger.services.groups.GroupJoin
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.groups.GroupsService
import chat.inly.messenger.services.groups.missingAlbums
import chat.inly.messenger.services.groups.missingEvents
import chat.inly.messenger.services.groups.shareAlbums
import chat.inly.messenger.services.messages.ReminderPlanner
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneId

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
        withTimeoutOrNull(30_000) {
            while (true) {
                g.chat.messages.sync()
                g.chat.messages.state.value.chats[key].orEmpty().firstOrNull(match)?.let { return@withTimeoutOrNull it }
                delay(300)
            }
            @Suppress("UNREACHABLE_CODE") null
        } ?: error(
            "не дождались: $what; " + g.chat.messages.state.value.chats[key].orEmpty().joinToString("; ") {
                "${it.id.take(8)} alb=${it.alb?.op} файл=${it.attachment?.run { "$localFile $available $transfer" }}"
            },
        )

    /** Ждёт условие по состоянию: оно догоняет историю на диске не сразу. */
    private suspend fun until(what: String, ready: () -> Boolean) {
        withTimeoutOrNull(10_000) { while (!ready()) delay(50) } ?: error("не дождались: $what")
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

    /** F38. Одноразовый сервер на loopback и AlbumInteropTests на отдельном симуляторе iOS. */
    @Test fun albumsWithIOS() = runBlocking {
        assumeTrue(server == "http://127.0.0.1:18838" && System.getenv("INLY_ALBUM_IOS") == "1")
        // Изолированное время жизни клиентов.
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        // Код одноразовой группы передаётся только в памяти на этой машине.
        val bridge = HttpServer.create(InetSocketAddress("127.0.0.1", 18839), 0)
        try {
            // Профиль Android с отдельным хранилищем.
            val phone = graph(scope, "f38-phone")
            // Связанный профиль десктопа.
            val desk = graph(scope, "f38-desktop", platform = "desktop")
            // Одноразовая привязка.
            val link = (desk.linkedDevices.linkCode() as BackendResult.Success).value
            check(phone.linkedDevices.link(link.code) is BackendResult.Success)
            for (g in listOf(phone, desk)) {
                g.communication.refresh()
                g.chat.messages.activate()
            }
            // Группа для этой проверки.
            val gid = phone.groups.create("F38", emptyList()).done("создание")
            // Ключ локальной истории.
            val key = GroupChat.key(gid)
            phone.groups.setJoinApproval(gid, false).done("без одобрения")
            desk.groups.refresh().done("группы")
            fun albums(g: DesktopGraph) = GroupAlbums.from(g.chat.messages.state.value.messages(key))
            // Два фото до вступления iOS: одно с телефона, одно с десктопа.
            suspend fun send(g: DesktopGraph, fill: Byte): String {
                val file = g.chat.messages.files.write(ByteArray(3000) { fill }, "jpg")
                val photo = ChatAttachment(AttachmentKind.IMAGE, "image/jpeg", size = 3000, width = 9, height = 9, localFile = file)
                check(g.chat.messages.sendAttachment(photo, "", key) == null)
                // Состояние догоняет историю не сразу: до SENT у строки ещё местный id.
                return await(g, key, "отправка фото") {
                    it.attachment?.localFile == file && it.delivery == MessageDelivery.SENT
                }.id
            }
            val first = send(phone, 1)
            val second = send(desk, 2)
            await(phone, key, "фото десктопа") { it.id == second && it.attachment?.localFile != null }
            val create = AlbumChange.create("Lake")
            check(phone.chat.messages.changeAlbum(key, create) == null)
            await(desk, key, "альбом телефона") { it.alb == create }
            for (change in albums(desk).albums.single().add(listOf(first, second))) {
                check(desk.chat.messages.changeAlbum(key, change) == null)
            }
            await(phone, key, "добавление десктопа") { it.alb?.add?.size == 2 }
            // Вступление — секундой позже фото.
            delay(1_500)
            // Ссылка действует до входа симулятора.
            val code = phone.groups.createInvite(gid).done("ссылка").substringAfterLast("/").toByteArray()
            bridge.createContext("/f38") { request ->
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
            phone.groups.refresh(gid)
            // Новичку показывает телефон, повтор уже не нужен.
            fun missing() = phone.groups.groups.value.first { it.group.id == gid }
                .missingAlbums(phone.chat.messages.state.value.messages(key))
            until("два действия и две копии") { missing().run { changes.size == 2 && copies.size == 2 } }
            // Время в секундах: отправленное в секунду вступления считается прежним.
            delay(1_100)
            phone.chat.messages.shareAlbums(key, missing(), Dispatchers.IO) { true }
            until("повтор не нужен") { missing().isEmpty }
            for (g in listOf(phone, desk)) {
                await(g, key, "название iOS") { it.alb?.name == "Sea" }
                until("три фото и название") {
                    albums(g).albums.singleOrNull()?.run { photos.size == 3 && name == "Sea" } == true
                }
                val photos = albums(g).albums.single().photos
                // Копии не подменяют исходные сообщения.
                assertTrue(photos.all { it.source?.alb == null })
                assertTrue(g.chat.messages.state.value.messages(key).none { it.alb != null && !it.isUnsent })
            }
            // Файл iOS из двух частей расшифрован.
            val own = await(desk, key, "фото iOS") { it.attachment?.size == 700_000L && it.attachment?.localFile != null }
            val file = desk.chat.messages.files.file(own.attachment?.localFile.orEmpty())
            assertTrue(file.readBytes().let { bytes -> bytes.size == 700_000 && bytes.all { it == 7.toByte() } })
            // Удаление у всех убирает фото из альбома на всех устройствах.
            check(phone.chat.messages.deleteForEveryone(first, key) == null)
            await(desk, key, "изъятие телефона") { it.alb?.drop == listOf(first) }
            for (g in listOf(phone, desk)) {
                await(g, key, "изъятие iOS") { it.alb?.drop == listOf(own.id) }
                until("осталось второе фото") {
                    albums(g).albums.singleOrNull()?.photos?.map { it.messageId } == listOf(second)
                }
            }
            check(desk.chat.messages.changeAlbum(key, albums(desk).albums.single().remove()) == null)
            await(phone, key, "удаление с десктопа") { it.outgoing && it.alb?.removed == true }
            until("альбом удалён") { albums(phone).albums.isEmpty() && albums(desk).albums.isEmpty() }
        } finally {
            bridge.stop(0)
            scope.cancel()
        }
    }

    /** F35. Одноразовый сервер на loopback и CalendarInteropTests на отдельном симуляторе iOS. */
    @Test fun calendarWithIOS() = runBlocking {
        assumeTrue(server == "http://127.0.0.1:18836" && System.getenv("INLY_CALENDAR_IOS") == "1")
        // Изолированное время жизни клиентов.
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        // Код одноразовой группы передаётся только в памяти на этой машине.
        val bridge = HttpServer.create(InetSocketAddress("127.0.0.1", 18837), 0)
        try {
            // Профиль Android с отдельным хранилищем.
            val phone = graph(scope, "f35-phone")
            // Связанный профиль десктопа.
            val desk = graph(scope, "f35-desktop", platform = "desktop")
            // Одноразовая привязка.
            val link = (desk.linkedDevices.linkCode() as BackendResult.Success).value
            check(phone.linkedDevices.link(link.code) is BackendResult.Success)
            for (g in listOf(phone, desk)) {
                g.communication.refresh()
                g.chat.messages.activate()
            }
            // Группа для этой проверки.
            val gid = phone.groups.create("F35", emptyList()).done("создание")
            // Ключ локальной истории.
            val key = GroupChat.key(gid)
            phone.groups.setJoinApproval(gid, false).done("без одобрения")
            desk.groups.refresh().done("группы")
            // Ссылка действует до входа симулятора.
            val code = phone.groups.createInvite(gid).done("ссылка").substringAfterLast("/").toByteArray()
            bridge.createContext("/f35") { request ->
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
                await(g, key, "событие iOS") { it.cal?.title == "Tea" }
                await(g, key, "день рождения iOS") { it.cal?.birthday == BirthDate(2, 29) }
            }
            fun events(g: DesktopGraph) = GroupCalendar.from(g.chat.messages.state.value.messages(key)).events
            // Событие с iOS: телефон переносит время, десктоп видит свою же копию.
            val first = events(phone).single { it.title == "Tea" }
            val later = checkNotNull(first.at) + 3600
            check(phone.chat.messages.changeCalendar(key, checkNotNull(first.edit("Tea", later, null))) == null)
            await(desk, key, "копия своего переноса") { it.outgoing && it.cal?.at == later }
            for (g in listOf(phone, desk)) {
                await(g, key, "переименование iOS") { it.cal?.title == "Green tea" }
                // Название с iOS и время с Android сошлись.
                assertEquals(later, events(g).single { it.title == "Green tea" }.at)
                assertEquals(0, g.chat.messages.state.value.unread(key))
            }
            // Новичок: повторяет десктоп, итог у всех прежний.
            val entry = desk.groups.groups.value.first { it.group.id == gid }
            val rows = desk.chat.messages.state.value.messages(key)
            val again = entry.copy(members = entry.members.map { it.copy(joinedAt = Long.MAX_VALUE) })
                .missingEvents(rows, 1_893_000_000, ZoneId.of("UTC"))
            assertEquals(3, again.size)
            for (change in again) check(desk.chat.messages.changeCalendar(key, change) == null)
            check(desk.chat.messages.changeCalendar(key, events(desk).single { it.birthday == null }.remove()) == null)
            await(phone, key, "удаление с десктопа") { it.outgoing && it.cal?.removed == true }
            for (g in listOf(phone, desk)) assertEquals(listOf("Anna"), events(g).map { it.title })
            // Напоминание привязанного десктопа. 28 февраля 2030, 9:05 UTC: 29-го в этом году нет.
            desk.chat.preferences.setReminder(key, events(desk).single().id, CalendarReminder.START)
            val moment = Instant.parse("2030-02-28T09:05:00Z").epochSecond
            val alerts = CalendarAlerts(ReminderPlanner(desk.chat, now = { moment }, zone = { ZoneId.of("UTC") }))
            val shown = CompletableDeferred<String>()
            val job = scope.launch { alerts.run { title, _ -> check(shown.complete(title)) { "показано дважды" } } }
            assertTrue("Anna" in withTimeout(10_000) { shown.await() })
            // Второй раз то же напоминание не приходит.
            delay(2_500)
            assertTrue(job.isActive)
            job.cancel()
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

    /** F39. SOS и отбой между iPhone, телефоном JVM и его компьютером: `scripts/check-sos.sh` (C-0117). */
    @Test fun sosWithIOS() = runBlocking {
        assumeTrue(server == "http://127.0.0.1:18835" && System.getenv("INLY_SOS_IOS") == "1")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val bridge = HttpServer.create(InetSocketAddress("127.0.0.1", 18836), 0)
        try {
            val phone = graph(scope, "f39-phone")
            val desk = graph(scope, "f39-desktop", platform = "desktop")
            val link = (desk.linkedDevices.linkCode() as BackendResult.Success).value
            check(phone.linkedDevices.link(link.code) is BackendResult.Success)
            for (g in listOf(phone, desk)) {
                g.communication.refresh()
                g.chat.messages.sync()
                g.chat.messages.activate()
            }
            val invite = phone.communication.createInvite() as? CommunicationResult.Done ?: error("приглашение")
            val code = invite.value.code.toByteArray()
            bridge.createContext("/f39") { request ->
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
            bridge.removeContext("/f39")
            desk.communication.refresh()
            sosBothWays(phone, desk, phone.communication.state.value.contacts.single().id)
        } finally {
            bridge.stop(0)
            scope.cancel()
        }
    }

    /** SOS iPhone с точкой и отбоем виден на обоих устройствах; затем свой SOS и отбой. */
    private suspend fun sosBothWays(phone: DesktopGraph, desk: DesktopGraph, contact: String) {
        for (g in listOf(phone, desk)) {
            val on = await(g, contact, "SOS iOS") { !it.outgoing && it.sos?.kind == SosKind.ON }
            val point = await(g, contact, "точка iOS") { !it.outgoing && it.location?.latitude == 52.51627 }
            val off = await(g, contact, "отбой iOS") { !it.outgoing && it.sos?.kind == SosKind.OFF }
            assertEquals(on.sos?.id, off.sos?.id)
            assertTrue(point.sos == null && on.location == null)
            assertEquals(setOf(false to on.sos?.id), SosMark.ended(g.chat.messages.state.value.messages(contact)))
        }
        // У десктопного графа сервиса SOS нет: отправляем тем же вызовом, что SosController на Android.
        val number = java.util.UUID.randomUUID().toString()
        suspend fun send(kind: SosKind) = check(
            phone.chat.messages.sendSos("SOS JVM", contact, SosMark.at(kind, number, Instant.now().epochSecond, ZoneId.systemDefault())) == null,
        ) { "SOS не принят" }
        send(SosKind.ON)
        await(desk, contact, "копия SOS") { it.outgoing && it.sos?.id == number && it.sos?.kind == SosKind.ON }
        // Доставку подтверждает iPhone, а не ответ сервера.
        await(phone, contact, "SOS доставлен") { it.outgoing && it.sos?.id == number && it.deliveredAt != null }
        send(SosKind.OFF)
        await(phone, contact, "отбой доставлен") { it.outgoing && it.sos?.kind == SosKind.OFF && it.deliveredAt != null }
        await(desk, contact, "копия отбоя") { it.outgoing && it.sos?.id == number && it.sos?.kind == SosKind.OFF }
        for (g in listOf(phone, desk)) assertEquals(5, g.chat.messages.state.value.messages(contact).size)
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
        locations(phone, desk, key)
    }

    /** F37. Телефон шлёт точку и трансляцию, iOS отвечает своей, обновляет её и останавливает. */
    private suspend fun locations(phone: DesktopGraph, desk: DesktopGraph, key: String) {
        val now = System.currentTimeMillis()
        val point = ChatLocation(latitude = 52.51627, longitude = 13.3777, accuracy = 12, at = now)
        val live = point.copy(liveSeconds = 900, until = now + 900_000)
        check(phone.chat.messages.sendLocation("📍 точка", key, point) == null) { "точка" }
        check(phone.chat.messages.sendLocation("📍 трансляция", key, live) == null) { "трансляция" }
        for (g in listOf(phone, desk)) await(g, key, "первая точка iOS") { it.isLiveFromIos(FIRST_LATITUDE) }
        for (g in listOf(phone, desk)) await(g, key, "новая точка iOS") { it.isLiveFromIos(NEXT_LATITUDE) }
        // iOS ждёт удаления трансляции телефона и только потом останавливает свою.
        val own = phone.chat.messages.state.value.messages(key).single { it.outgoing && it.location?.isLive == true }
        check(phone.chat.messages.deleteForEveryone(own.id, key) == null) { "удаление трансляции" }
        for (g in listOf(phone, desk)) {
            val ended = await(g, key, "конец трансляции iOS") { !it.outgoing && it.location?.ended == true }
            assertFalse(ended.location?.hasPoint == true)
        }
    }

    /** Идущая трансляция iOS с широтой [latitude]. */
    private fun ChatMessage.isLiveFromIos(latitude: Double): Boolean =
        !outgoing && location?.isLive == true && location?.latitude == latitude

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
            // ERR-0372: правка сообщения, написанного до вступления В, доходит до Б и десктопа, но не до В.
            val old = await(a, key, "нет своего сообщения") { it.text == "всем привет" }
            assertNull(a.chat.messages.edit(old.id, key, "всем привет, исправлено"))
            for (g in listOf(b, desk)) await(g, key, "правка не дошла") { it.text == "всем привет, исправлено" }
            check(a.chat.messages.send("после правки", key) == null) { "отправка после правки" }
            await(v, key, "В не получила сообщение после правки") { it.text == "после правки" }
            assertFalse(v.chat.messages.state.value.chats[key].orEmpty().any { it.text == "всем привет, исправлено" })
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

    private companion object {
        /** Широты трансляции iOS: начало и обновление (ArrivalInteropTests). */
        const val FIRST_LATITUDE = 53.1
        const val NEXT_LATITUDE = 53.2
    }
}
