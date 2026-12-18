/*
 * DesktopGroupCallLiveTest.kt
 * Inly Android · Десктоп · Приёмка звонка с двух телефонов
 *
 * Что делает: открывает одну пустую группу во временной паре устройств и проверяет плашку в DesktopApp.
 * Зачем: проверить настоящий звонок без доступа виртуальной машины к профилям и истории телефонов.
 * Связи: DesktopGraph, DesktopAppState, protocol/group-calls.md, desktop-windows-call.yml.
 */
package chat.inly.desktop

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import chat.inly.desktop.ui.DesktopApp
import chat.inly.desktop.ui.DesktopAppState
import chat.inly.desktop.ui.DesktopStrings
import chat.inly.messenger.core.constants.AppLinks
import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.core.util.DefaultDispatcherProvider
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.ServicesConfig
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.desktop.DesktopGraph
import chat.inly.messenger.services.desktop.DesktopLink
import chat.inly.messenger.services.groupcall.HttpGroupCallsBackend
import chat.inly.messenger.services.groups.GroupResult
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import org.junit.Assume.assumeTrue
import org.junit.Test

/** F29. Только по явному запуску, два участника звонят снаружи. */
class DesktopGroupCallLiveTest {
    /** Только обезличенные отметки и заголовки тестового чата. */
    private val out = File("build/live-call")

    /** Отдельное хранилище каждого устройства. */
    private fun graph(scope: CoroutineScope, folder: File, url: String, platform: String) = DesktopGraph(
        ServicesConfig(
            dispatchers = DefaultDispatcherProvider(),
            clock = object : Clock { override fun nowNanos() = System.nanoTime() },
            scope = scope,
            backendUrl = url,
        ),
        dataDir = folder.apply { mkdirs() },
        platform = platform,
    )

    /** Содержимое ответа может включать ссылку. Не писать его в лог при ошибке. */
    private fun <T> GroupResult<T>.done(step: String): T =
        (this as? GroupResult.Done)?.value ?: error(step)

    /** Локальный прогон допускает только loopback. Реальный — только отдельная ручная задача Windows. */
    @Test fun observeFromLinkedDesktop() = runBlocking<Unit> {
        // Произвольный запуск остальных тестов не создаёт профиль.
        val mode = System.getenv("INLY_DESKTOP_CALL")
        assumeTrue(mode != null)
        // Адрес нельзя передать произвольно из workflow.
        val local = mode == "local"
        val server = if (local) {
            System.getenv("INLY_TEST_SERVER").also { require(it.matches(Regex("http://127[.]0[.]0[.]1:[0-9]+"))) }
        } else {
            require(mode == "phones" && System.getenv("RUNNER_OS") == "Windows")
            require(System.getenv("GITHUB_EVENT_NAME") == "workflow_dispatch")
            require(System.getenv("GITHUB_WORKFLOW") == "desktop-windows-call")
            AppLinks.DEFAULT_BACKEND_ADDRESS
        }
        // Номер запуска нужен оператору для поиска единственной временной группы.
        val suffix = if (local) "local" else System.getenv("GITHUB_RUN_ID") + "-" + System.getenv("GITHUB_RUN_ATTEMPT")
        val title = "Win QA $suffix"
        val root = Files.createTempDirectory("inly-live-").toFile()
        val primary = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val linked = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val owner = graph(primary, File(root, "owner"), server, "android")
        val desk = graph(linked, File(root, "desktop"), server, "desktop")
        val groups = checkNotNull(owner.chat.groups)
        var group: String? = null
        out.mkdirs()
        File(out, "result.txt").writeText("")
        try {
            withTimeout(15 * 60_000L) {
                // Код привязки и ссылка не покидают этот клиент через CI.
                val code = (desk.linkedDevices.linkCode() as? BackendResult.Success)?.value ?: error("link code")
                check(owner.linkedDevices.link(code.code) is BackendResult.Success)
                check(desk.checkLink() == DesktopLink.LINKED)
                // Группа принадлежит только этому запуску.
                val id = groups.create(title, emptyList()).done("create")
                group = id
                groups.setJoinApproval(id, false).done("approval")
                // Чат остаётся открытым на протяжении всего звонка.
                val state = DesktopAppState(desk, linked)
                state.start()
                state.groups.first { entries -> entries.any { it.group.id == id } }
                state.select(GroupChat.key(id))
                state.selectedGroup.first { it?.group?.id == id }
                // Для физических устройств приглашение открывается отдельно с доверенного Mac.
                val invite = groups.createInvite(id).done("invite")
                if (local) launch { rehearse(server, root, id, invite.substringAfterLast('/')) }
                // Только два телефона. Отозвать ссылку до начала проверки.
                val entry = state.selectedGroup.first { (it?.group?.memberCount ?: 0) >= 3 }!!
                groups.revokeInvite(id).done("revoke")
                // Наблюдатель не должен оказаться в составе комнаты.
                val phones = entry.members.filterNot { it.me }.map { it.memberId }.toSet()
                check(phones.size == 2 && entry.group.memberCount == 3)
                try {
                    observe(state, id, title, phones)
                    // Только на стенде: проверить потерю доступа, пока звонок ещё идёт (ERR-0160).
                    if (local) {
                        // Временный владелец двух других групп. Десктоп остаётся привязан к участнику.
                        val moderator = graph(primary, File(root, "moderator"), server, "android")
                        withTimeout(60_000L) {
                            checkAccessLoss(moderator, owner, desk, state, delete = false)
                            checkAccessLoss(moderator, owner, desk, state, delete = true)
                        }
                    }
                } finally {
                    // При ошибке проверки дать телефонам закончить разговор до удаления группы.
                    withContext(NonCancellable) {
                        // Запрос от владельца временной группы не зависит от окна наблюдателя.
                        val backend = HttpGroupCallsBackend(owner.httpBackend.gateway)
                        withTimeoutOrNull(180_000L) {
                            while (true) {
                                // Состояние комнаты проверяем отдельно от плашки.
                                val reply = backend.active(id)
                                if (reply is BackendResult.Success && reply.value == null) break
                                delay(4_000)
                            }
                        }
                    }
                }
            }
        } finally {
            withContext(NonCancellable) {
                // Удаляем исключительно созданную здесь группу и чистую учётку с её привязкой.
                linked.coroutineContext[Job]!!.cancelAndJoin()
                try {
                    group?.let { groups.delete(it).done("delete test group") }
                } finally {
                    try {
                        check(owner.backend.deleteDevice() is BackendResult.Success)
                        File(out, "result.txt").appendText("temporary account removed\n")
                    } finally {
                        primary.coroutineContext[Job]!!.cancelAndJoin()
                        root.deleteRecursively()
                    }
                }
            }
        }
    }

    /** Только на изолированном сервере вместо внешних телефонов участвуют два тестовых клиента. */
    private suspend fun rehearse(server: String, root: File, id: String, code: String) {
        require(server.startsWith("http://127.0.0.1:"))
        // Записи существуют только в одноразовой локальной базе.
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        try {
            // Локальные клиенты входят по той же ссылке, что и настоящие телефоны.
            val calls = listOf("a", "b").map { name ->
                // Используются обычные сетевые маршруты, без прямой записи состояния в наблюдатель.
                val client = graph(scope, File(root, name), server, "android")
                checkNotNull(client.chat.groups).join(code).done("local join")
                HttpGroupCallsBackend(client.httpBackend.gateway)
            }
            delay(3_000)
            // Сначала инициатор, затем поздний вход и поочерёдный выход.
            val call = (calls.first().start(id, "local", false) as BackendResult.Success).value.call
            // Локально нет медиапотока. Вписаться между отметкой 55 с и очисткой PENDING_S (60 с).
            delay(57_000)
            check(calls.last().join(call.id) is BackendResult.Success)
            delay(900)
            check(calls.last().leave(call.id) is BackendResult.Success)
            delay(900)
            check(calls.first().leave(call.id) is BackendResult.Success)
        } finally {
            scope.coroutineContext[Job]!!.cancelAndJoin()
        }
    }

    /** Локально исключаем связанный профиль или удаляем группу до выхода инициатора из комнаты. */
    private suspend fun checkAccessLoss(
        moderator: DesktopGraph,
        member: DesktopGraph,
        desk: DesktopGraph,
        state: DesktopAppState,
        delete: Boolean,
    ) {
        // Только новые группы владельца, созданного на одноразовом локальном сервере.
        val stage = if (delete) "deleted" else "removed"
        val groups = checkNotNull(moderator.chat.groups)
        val id = groups.create("Local $stage", emptyList()).done("create $stage")
        groups.setJoinApproval(id, false).done("approval $stage")
        // Телефон, к которому привязан десктоп, вступает в группу по одноразовой для теста ссылке.
        val code = groups.createInvite(id).done("invite $stage").substringAfterLast('/')
        checkNotNull(member.chat.groups).join(code).done("join $stage")
        checkNotNull(desk.chat.groups).refresh(id).done("open $stage")
        state.select(GroupChat.key(id))
        // Запоминаем id участника до исключения из каталога.
        val entry = state.selectedGroup.first { it?.group?.id == id }!!
        // Ждём звонка в открытом чате, затем меняем только членство.
        val calls = HttpGroupCallsBackend(moderator.httpBackend.gateway)
        val call = (calls.start(id, stage, false) as BackendResult.Success).value.call
        state.selectedGroupCall.first { it?.id == call.id }
        if (delete) groups.delete(id).done(stage)
        else groups.removeMember(id, entry.group.myMemberId).done(stage)
        state.selectedGroup.first { it == null }
        state.selectedGroupCall.first { it == null }
        check(state.selected.value == GroupChat.key(id))
        // Даже запоздалый кадр состава не должен вернуть плашку до сверки с сервером.
        desk.groupCallWatch.onCall(call.copy(participants = call.participants + entry.group.myMemberId))
        check(withTimeoutOrNull(500L) { state.selectedGroupCall.first { it != null } } == null)
        desk.groupCallWatch.refresh(id)
        check(desk.groupCallWatch.active.value[id] == null) { "calls/active after $stage" }
        calls.leave(call.id)
        if (!delete) groups.delete(id).done("cleanup $stage")
        File(out, "result.txt").appendText("$stage banner hidden, late frame ignored, active cleared\n")
    }

    /** Проверяем весь путь в одном открытом чате. Повторные кадры с тем же составом не считаем сменой. */
    private suspend fun observe(state: DesktopAppState, id: String, title: String, phones: Set<String>) = coroutineScope {
        // Нулевое начальное состояние отличается от завершения комнаты.
        val events = state.selectedGroupCall
            .distinctUntilChangedBy { it?.let { call -> call.id to call.participants.toSet() } }
            .dropWhile { it == null }
            .produceIn(this)
        val scene = ImageComposeScene(960, 680, Density(1f)) {
            InlyDesktopTheme(darkTheme = false) { DesktopApp(state) }
        }
        // У сцены в тесте нет цикла окна. Обрабатываем кадры и во время ожидания звонка.
        val frames = launch {
            while (isActive) {
                Snapshot.sendApplyNotifications()
                scene.render().close()
                delay(120)
            }
        }
        // Не прерывать наблюдение за звонком, если отдельный кадр не прошёл проверку.
        val missing = mutableListOf<String>()
        try {
            // Отсчёт идёт от первого состояния комнаты у наблюдателя.
            val start = checkNotNull(events.receive())
            val since = System.nanoTime()
            val caller = start.startedBy
            check(start.groupId == id && caller in phones && start.participants == listOf(caller))
            suspend fun record(stage: String, participants: Set<String>) {
                // Состояние интерфейса сверяется с тем же звонком и той же группой.
                val call = state.selectedGroupCall.value
                check(state.link.value == DesktopLink.LINKED && state.selected.value == GroupChat.key(id))
                check(state.selectedGroup.value?.group?.memberCount == 3)
                if (participants.isEmpty()) check(call == null)
                else check(call?.id == start.id && call.participants.toSet() == participants)
                // Записываем время получения состояния до проверки рендера.
                val elapsed = (System.nanoTime() - since) / 1_000_000
                val render = capture(scene, title, stage, participants.size)
                File(out, "result.txt").appendText("$stage count=${participants.size} elapsed_ms=$elapsed ui=$render\n")
                if (render != "ok") missing.add(stage)
            }
            record("01-start", setOf(caller))
            check(withTimeoutOrNull(55_000L) { events.receive(); true } == null) { "changed before 55s" }
            record("02-wait", setOf(caller))
            check(events.receive()?.participants?.toSet() == phones)
            record("03-joined", phones)
            check(events.receive()?.participants == listOf(caller))
            record("04-left", setOf(caller))
            check(events.receive() == null)
            record("05-ended", emptySet())
            check(missing.isEmpty()) { "Проверить кадры $missing" }
        } finally {
            events.cancel()
            frames.cancelAndJoin()
            scene.close()
        }
    }

    /** Позиции текстов нужны для поиска шапки под системным предупреждением о второй копии. */
    private fun SemanticsNode.labels(): List<Pair<String, Float>> =
        (if (config.contains(SemanticsProperties.Text)) {
            config[SemanticsProperties.Text].map { it.text to boundsInRoot.center.y }
        } else emptyList()) + children.flatMap { it.labels() }

    /** В артефакт попадает только верх выбранного тестового чата после проверки названия и текста плашки. */
    private suspend fun capture(scene: ImageComposeScene, title: String, stage: String, count: Int): String {
        // Только признаки ожидаемых элементов, без содержимого чата.
        var observed = "no frame"
        repeat(40) {
            Snapshot.sendApplyNotifications()
            scene.render().use { image ->
                // Ждём обновления Compose, отдельно проверяем исчезновение плашки.
                val positions = scene.semanticsOwners.flatMap { it.rootSemanticsNode.labels() }
                val labels = positions.map { it.first }
                val center = positions.firstOrNull { it.first == DesktopStrings.leaveGroup }?.second
                val counts = (0..6).filter { DesktopStrings.groupCallBar(it) in labels }
                observed = "header=${center != null} title=${title in labels} banners=$counts"
                if (center != null && title in labels && counts == (if (count == 0) emptyList() else listOf(count))) {
                    // Панель чата справа от списка шириной 300 dp, шапка и плашка занимают 97 dp.
                    Surface.makeRasterN32Premul(660, 97).use { header ->
                        header.canvas.drawImage(image, -300f, 32f - center)
                        header.makeImageSnapshot().use { frame ->
                            frame.encodeToData(EncodedImageFormat.PNG)!!.use { File(out, "$stage.png").writeBytes(it.bytes) }
                        }
                    }
                    return "ok"
                }
            }
            delay(120)
        }
        return observed
    }
}
