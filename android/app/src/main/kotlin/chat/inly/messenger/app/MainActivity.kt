/*
 * MainActivity.kt
 * Inly Android · App · Вход
 *
 * Что делает: единственная Activity приложения: включает отрисовку под системными панелями, передаёт приложению
 * отладочные флаги запуска, место перехода по ссылке — сервису касаний и показывает корень интерфейса в теме кита.
 * Зачем: всё остальное — Compose; Activity остаётся тонкой границей с Android.
 * Связи: объявлена в манифесте как экран-вход; показывает AppRoot; зависимости — AppContainer через
 * InlyViewModelFactory; флаги — `launchOptionsOf` (отладочная и магазинная реализации); место перехода по ссылке —
 * PushIntents → PushTaps (переход делает корень).
 */

package chat.inly.messenger.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.app.debug.adoptDebugScan
import chat.inly.messenger.app.debug.launchOptionsOf
import chat.inly.messenger.app.di.InlyViewModelFactory
import chat.inly.messenger.app.entry.GroupLinkInbox
import chat.inly.messenger.app.entry.InviteIntents
import chat.inly.messenger.app.messages.MessageIntents
import chat.inly.messenger.app.push.PushIntents
import chat.inly.messenger.app.root.AppRoot
import chat.inly.messenger.app.share.ShareIntents
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.lock.AppLockScreen
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** Экран-вход приложения. */
class MainActivity : FragmentActivity() {
    /** Окно Google «выберите аккаунт для копии переписки» (C-0065): ответ — сервису копии. */
    private val driveConsent =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            val backup = (application as InlyApplication).container.services.backup
            lifecycleScope.launch { backup.onConsent(result.data) }
        }

    /** Показывает корень интерфейса; тема следует за темой системы. */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Экран рисуется под системными панелями: при targetSdk 36 это обязательно; отступы делает кит.
        enableEdgeToEdge()
        // Приложение с контейнером зависимостей; флаги запуска должны попасть в него до создания контейнера.
        val app = application as InlyApplication
        app.adoptLaunchOptions(launchOptionsOf(intent))
        adoptDebugScan(intent)
        // Фабрика ViewModel над контейнером приложения (ручное внедрение, ADR-A03).
        val factory = InlyViewModelFactory.from(app.container)
        // Пересоздание (поворот, тема) повторяет старый интент — просьба ярлыка уже забрана.
        if (savedInstanceState == null) adoptLaunchIntent(intent)
        askBackupAccount(app)
        setContent {
            // Выбор темы в Настройках: «как в системе», светлая или тёмная — приложение перекрашивается сразу.
            val choice by app.container.services.appearance.appearance.collectAsState()
            val dark = choice.isDark(systemIsDark = isSystemInDarkTheme())
            // Значки системных панелей — по теме приложения, а не только по теме системы.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(CLEAR, CLEAR) { dark },
                    navigationBarStyle = SystemBarStyle.auto(CLEAR, CLEAR) { dark },
                )
                onDispose {}
            }
            // Блокировка кодом (C-0047): поверх всего экран кода, интерфейс под ним не читается с экрана.
            val locked by app.container.services.appLock.locked.collectAsState()
            // Код задан: содержимое скрыто в «Недавних».
            val lockEnabled by app.container.services.appLock.settings.collectAsState()
            LaunchedEffect(lockEnabled.enabled) { hideInRecents(lockEnabled.enabled) }
            InlyTheme(darkTheme = dark, reading = rememberReading(app.container.services.appearance)) {
                Box(modifier = Modifier.semantics { testTagsAsResourceId = true }) {
                    // Метки TestTags видны в `uiautomator` и отчётах Play как resource-id: проверки по adb.
                    AppRoot(
                        factory = factory,
                        modifier = if (locked) Modifier.clearAndSetSemantics {} else Modifier,
                    )
                    if (locked) {
                        AppLockScreen(
                            viewModel = viewModel(factory = factory),
                            onBiometric = biometricPrompt(app).takeIf { app.container.biometric.canUse() },
                            onExit = { moveTaskToBack(true) },
                            // Касания не проходят к интерфейсу под экраном.
                            modifier = Modifier.pointerInput(Unit) {
                                awaitPointerEventScope { while (true) awaitPointerEvent() }
                            },
                        )
                    }
                }
            }
        }
    }

    /** Приложение на виду: канал устройства открыт, лента сообщений забирается (блок H). */
    override fun onStart() {
        super.onStart()
        (application as InlyApplication).container.apply {
            services.appLock.movedToForeground()
            // Канал и лента — пока на экране хоть одно окно приложения или идёт групповой звонок (ERR-0123).
            messagesPresence.windowShown()
            inForeground = messagesPresence.anyWindowShown
            liveLocation.onForeground()
            // Связанные устройства (C-0040): список и метки привязанным — при каждом открытии.
            lifecycleScope.launch {
                // Канал устройства должен успеть открыться, иначе кадр меток пропадёт.
                kotlinx.coroutines.delay(CHANNEL_OPEN_DELAY_MS)
                services.linkedDevices.refresh()
                services.linkedDevices.publishLabels(services.communicationPrefs.prefs.value.names)
            }
            // Правки в телефонной книге — при каждом открытии (C-0018, ADR-043).
            lifecycleScope.launch { phoneBook.refresh() }
        }
    }

    /** Касание экрана: сигнал SOS открытого чата замолкает. На экране кода чат не виден, сигнал остаётся. */
    override fun onUserInteraction() {
        super.onUserInteraction()
        (application as InlyApplication).container.messagePush.onTouch()
    }

    /** Приложение скрыто: канал закрыт, история записана на диск. */
    override fun onStop() {
        (application as InlyApplication).container.apply {
            services.appLock.movedToBackground()
            messagesPresence.windowHidden()
            inForeground = messagesPresence.anyWindowShown
            // Копия переписки раз в сутки (C-0065): после того как история записана на диск.
            services.backupInBackground()
        }
        super.onStop()
    }

    /**
     * Копия переписки включена по умолчанию (C-0065, ADR-070): когда появилась резервная фраза, один раз показать окно
     * Google выбора аккаунта; отказ — копия ждёт кнопки в Настройках.
     */
    private fun askBackupAccount(app: InlyApplication) {
        val backup = app.container.services.backup
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                backup.askAccount.filter { it }.collect {
                    backup.connect()?.let { driveConsent.launch(IntentSenderRequest.Builder(it.intentSender).build()) }
                }
            }
        }
    }

    /** Приложение уже открыто, пришёл интент ярлыка, плитки или касания пуша (Activity — `singleTop`). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        adoptDebugScan(intent)
        adoptLaunchIntent(intent)
    }

    /**
     * Место перехода — из касания уведомления или ссылки `inly://<место>` — ждёт корень интерфейса; код приглашения из
     * ссылки ждёт там же.
     */
    private fun adoptLaunchIntent(intent: Intent?) {
        // Контейнер приложения: флаги запуска уже приняты.
        val container = (application as InlyApplication).container
        ShareIntents.contentOf(intent, contentResolver)?.let(container.shareInbox::offer)
        // Касание уведомления сообщения: чат с контактом ждёт корень интерфейса.
        MessageIntents.contactOf(intent)?.let(container.chatOpenInbox::offer)
        // Действие Inly в карточке контакта телефона (C-0018): «Написать» — чат, «Позвонить / Видео» — звонок.
        container.phoneContacts.requestOf(intent)?.let { request ->
            when (request.action) {
                chat.inly.messenger.app.contacts.PhoneContactAction.MESSAGE ->
                    container.chatOpenInbox.offer(request.contactId)
                else -> container.callOpenInbox.offer(request.contactId)
            }
        }
        // Пересоздание (поворот, тема) повторяет интент ссылки; из списка недавних ссылка не работает.
        val fromHistory = intent != null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!fromHistory) PushIntents.linkOf(intent)?.let(container.services.pushTaps::openLink)
        // Ссылка приглашения `https://inly.chat/c/<код>` или `inly://c/<код>`: экран «Добавить в контакты?».
        if (!fromHistory) InviteIntents.codeOf(intent)?.let(container.services.incomingLinks::receive)
        // Ссылка группы `https://inly.chat/g/<код>` или `inly://g/<код>`: экран вступления в группу.
        if (!fromHistory) InviteIntents.groupCodeOf(intent)?.let(GroupLinkInbox::offer)
    }

    /** Запрос отпечатка или лица над этой Activity. */
    private fun biometricPrompt(app: InlyApplication): (() -> Unit) -> Unit =
        { onSuccess -> app.container.biometric.prompt(this, onSuccess) }

    /**
     * Код задан — содержимое не видно в «Недавних» (ADR-066): Android 13+ — без снимка экрана, ниже — FLAG_SECURE
     * (он же запрещает скриншоты).
     */
    private fun hideInRecents(hide: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(!hide)
        } else if (hide) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /** Постоянные значения Activity. */
    private companion object {
        /** Прозрачный цвет системных панелей (`0x00000000`): под ними рисует сам интерфейс. */
        const val CLEAR: Int = 0
    }
}

/** Запас на открытие канала устройства после показа экрана, мс. */
private const val CHANNEL_OPEN_DELAY_MS = 3_000L
