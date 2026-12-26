// Точка входа десктопа Inly (C-0027): окно с темой кита и двумя панелями — «Чаты» слева, переписка справа,
// экран звонка поверх (Ф4), меню окна «Inly» → «Настройки…» (Cmd+,) и «Выйти» (Cmd+Q).
// Крестик окна не выходит из приложения, а прячет окно в трей: иначе не придут входящие звонки (C-0027 Ф4).
// Вход по ключу уже внутри DesktopGraph (своё устройство, ADR-054).
package chat.inly.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import chat.inly.desktop.ui.DesktopApp
import chat.inly.desktop.ui.DesktopAppState
import chat.inly.desktop.ui.DesktopStrings
import chat.inly.messenger.core.constants.AppLinks
import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.core.util.DefaultDispatcherProvider
import chat.inly.messenger.designsystem.tokens.InlyColors
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.services.ServicesConfig
import chat.inly.messenger.services.desktop.DesktopGraph
import chat.inly.messenger.services.desktop.DesktopInstall
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** Размер окна при первом запуске. */
internal val DefaultWindowSize = DpSize(960.dp, 680.dp)

/** Подпись уведомления в трее: приложение, от которого оно пришло. */
private const val TRAY_TITLE = "Inly"

fun main() {
    // Самопроверка звонков (C-0062): -Dinly.webrtcSelfTest=true — поднять WebRTC и микрофон, напечатать итог и выйти.
    if (System.getProperty("inly.webrtcSelfTest") == "true") {
        val result = runCatching {
            val adm = dev.onvoid.webrtc.media.audio.AudioDeviceModule()
            val factory = dev.onvoid.webrtc.PeerConnectionFactory(adm)
            val mics = dev.onvoid.webrtc.media.MediaDevices.getAudioCaptureDevices().size
            val cams = dev.onvoid.webrtc.media.MediaDevices.getVideoCaptureDevices().size
            factory.dispose()
            adm.dispose()
            // libsignal (C-0049): ключ — значит нативная библиотека загрузилась.
            org.signal.libsignal.protocol.IdentityKeyPair.generate()
            "OK mics=$mics cams=$cams signal=ok"
        }.getOrElse { "FAIL ${it::class.simpleName}: ${it.message}" }
        println("WEBRTC_SELFTEST $result")
        kotlin.system.exitProcess(0)
    }
    // Самопроверка поиска копий (C-0062): -Dinly.copiesSelfTest=true — напечатать найденные копии и выйти.
    if (System.getProperty("inly.copiesSelfTest") == "true") {
        println("COPIES_SELFTEST ${DesktopInstall.otherCopies()}")
        kotlin.system.exitProcess(0)
    }
    // Журнал в консоль для разбора на Mac (C-0062): -Dinly.logStdout=true; в журнале нет текстов и ключей (AppLog).
    if (System.getProperty("inly.logStdout") == "true") {
        chat.inly.messenger.core.logging.AppLog.install { line -> println("${java.time.LocalTime.now()} $line") }
    }
    System.getProperty("inly.selfTest")?.let { mode ->
        runSelfTest(mode, serverAddress())
        kotlin.system.exitProcess(0)
    }
    // Одна установка на Mac (C-0062): данные старой версии с сайта — в песочницу; второй экземпляр сразу выходит.
    DesktopInstall.migrateLegacy()
    if (!DesktopInstall.acquireSingleInstance()) kotlin.system.exitProcess(0)
    runApp()
}

private fun runApp() = application {
    // Область приложения: сеть, диск и канал устройства живут, пока открыто окно.
    val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main) }
    // Граф сервисов десктопа и состояние окна поверх него; канал включается сразу.
    val state = remember {
        DesktopAppState(
            graph = DesktopGraph(
                ServicesConfig(
                    dispatchers = DefaultDispatcherProvider(),
                    clock = DesktopClock,
                    scope = scope,
                    backendUrl = serverAddress(),
                ),
            ),
            scope = scope,
        ).also { it.start() }
    }
    // Окно закрыто: корутины приложения останавливаются.
    DisposableEffect(Unit) { onDispose { scope.cancel() } }
    // Тема окна: выбор в настройках; «Системная» — как в системе.
    val appearance by state.appearance.collectAsState()
    val reading by state.reading.collectAsState()
    val dark = appearance.isDark(isSystemInDarkTheme())
    // Окно настроек: открывается кнопкой в шапке списка и пунктом меню окна.
    var settingsOpen by remember { mutableStateOf(false) }
    // Окно видно: крестик прячет его в трей, показывают «Открыть Inly» и входящий звонок.
    var windowVisible by remember { mutableStateOf(true) }
    // Просьба вывести окно вперёд: растёт с каждым показом — окно уже было на виду, а его всё равно зовут.
    var bringToFront by remember { mutableIntStateOf(0) }
    // Звонок: входящий при скрытом окне показывает окно и уведомление в трее.
    val call by state.callState.collectAsState()
    val callPeerName by state.callPeerName.collectAsState()
    val trayState = rememberTrayState()
    val traySupported = isTraySupported
    LaunchedEffect(call.serial, call.phase) {
        if (call.phase == CallPhase.Incoming) {
            val hidden = !windowVisible
            windowVisible = true
            bringToFront++
            if (hidden && traySupported) {
                trayState.sendNotification(Notification(TRAY_TITLE, "${DesktopStrings.incomingCall}: $callPeerName"))
            }
        }
    }
    // SOS близких (C-0117): окно выходит вперёд, как при звонке; без трея остаётся только оно.
    LaunchedEffect(traySupported) {
        state.watchSos { title, text ->
            windowVisible = true
            bringToFront++
            if (traySupported) trayState.sendNotification(Notification(title, text, Notification.Type.Warning))
        }
    }
    // Напоминания календаря групп: без трея показать их нечем, поэтому и не отмечаем показанными.
    LaunchedEffect(traySupported) {
        if (traySupported) state.calendarAlerts.run { title, text -> trayState.sendNotification(Notification(title, text)) }
    }
    // Клик по значку в Dock (или повторный запуск .app) при скрытом в трей окне — показать окно, как принято на Mac (ERR-0079).
    DisposableEffect(Unit) {
        val desktop = runCatching { java.awt.Desktop.getDesktop() }.getOrNull()
        val listener = java.awt.desktop.AppReopenedListener {
            windowVisible = true
            bringToFront++
        }
        val supported = desktop?.isSupported(java.awt.Desktop.Action.APP_EVENT_REOPENED) == true
        if (supported) desktop!!.addAppEventListener(listener)
        onDispose { if (supported) desktop!!.removeAppEventListener(listener) }
    }
    // Трей: «Открыть Inly» показывает окно, «Выйти» — единственный способ закрыть приложение вместе с Cmd+Q.
    if (traySupported) {
        Tray(
            icon = remember(dark) { TrayDot(if (dark) InlyColors.dark.accent else InlyColors.light.accent) },
            state = trayState,
            tooltip = TRAY_TITLE,
            onAction = {
                windowVisible = true
                bringToFront++
            },
            menu = {
                Item(
                    DesktopStrings.openApp,
                    onClick = {
                        windowVisible = true
                        bringToFront++
                    },
                )
                Item(DesktopStrings.quit, onClick = ::exitApplication)
            },
        )
    }
    Window(
        onCloseRequest = {
            // Крестик прячет окно: приложение живёт в трее и ждёт входящих. Без трея закрытие — выход.
            if (traySupported) windowVisible = false else exitApplication()
        },
        title = TRAY_TITLE,
        // Значок окна и Dock при запуске не из .app (Windows, :desktop:run).
        icon = painterResource("inly-icon.png"),
        state = rememberWindowState(size = DefaultWindowSize),
        visible = windowVisible,
    ) {
        // Окно показали (трей, входящий звонок): выводим его вперёд и отдаём клавиатуру.
        LaunchedEffect(windowVisible, bringToFront) {
            if (windowVisible) {
                window.toFront()
                window.requestFocus()
            }
        }
        MenuBar {
            Menu("Inly") {
                Item(DesktopStrings.settingsMenu, onClick = { settingsOpen = true }, shortcut = KeyShortcut(Key.Comma, meta = true))
                Item(DesktopStrings.quit, onClick = ::exitApplication, shortcut = KeyShortcut(Key.Q, meta = true))
            }
        }
        InlyDesktopTheme(darkTheme = dark, reading = reading) {
            DesktopApp(state = state, settingsOpen = settingsOpen, onSettingsOpen = { open -> settingsOpen = open })
        }
    }
}

/**
 * Знак в трее: круг цвета акцента — иконки кита собираются только на Android (`InlyIcon`), а в трее Mac
 * и Windows нужна простая фигура; подпись и меню дают понять, что это.
 *
 * @property color цвет круга.
 */
private class TrayDot(private val color: Color) : Painter() {
    /** Знак в трее квадратный: размер иконки кита. */
    override val intrinsicSize: Size = Size(InlySize.iconLarge.value, InlySize.iconLarge.value)

    /** Круг на всю плитку знака. */
    override fun DrawScope.onDraw() {
        drawCircle(color = color, radius = size.minDimension / 2f)
    }
}

/** Адрес сервера: `-Dinly.server=…` для отладки, иначе адрес из настроек сервисов (client-config). */
private fun serverAddress(): String =
    System.getProperty(SERVER_PROPERTY)?.takeIf { it.isNotBlank() } ?: AppLinks.DEFAULT_BACKEND_ADDRESS

/** Имя свойства запуска с адресом сервера. */
private const val SERVER_PROPERTY = "inly.server"

/** Монотонные часы: сроки повторов и «печатает…» без календарных сдвигов системы. */
private object DesktopClock : Clock {
    override fun nowNanos(): Long = System.nanoTime()
}

/** Заглушка стартового экрана Ф1: остаётся для теста кадров. */
@Composable
internal fun StartScreen() {
    Column(
        Modifier.fillMaxSize().background(InlyDesktop.colors.screenBackground),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Inly", style = InlyDesktop.typography.style(InlyTextStyle.entries.first()), color = InlyDesktop.colors.wordmark)
        Text("Десктоп · скоро", color = InlyDesktop.colors.textSecondary)
    }
}
