/*
 * MainActivity.kt
 * Inly Android · App · Вход
 *
 * Что делает: единственная Activity приложения: включает отрисовку под системными панелями, передаёт приложению
 * отладочные флаги запуска, касание пуша — сервису касаний и показывает корень интерфейса в теме кита.
 * Зачем: всё остальное — Compose; Activity остаётся тонкой границей с Android.
 * Связи: объявлена в манифесте как экран-вход; показывает AppRoot; зависимости — AppContainer через
 * InlyViewModelFactory; флаги — `launchOptionsOf` (отладочная и магазинная реализации); касание пуша —
 * PushIntents → PushTaps (переход делает корень).
 */

package chat.inly.messenger.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.lifecycleScope
import chat.inly.messenger.app.debug.launchOptionsOf
import chat.inly.messenger.app.di.InlyViewModelFactory
import chat.inly.messenger.app.entry.InviteIntents
import chat.inly.messenger.app.messages.MessageIntents
import chat.inly.messenger.app.push.PushIntents
import chat.inly.messenger.app.root.AppRoot
import chat.inly.messenger.app.share.ShareIntents
import chat.inly.messenger.designsystem.theme.InlyTheme
import kotlinx.coroutines.launch

/** Экран-вход приложения. */
class MainActivity : ComponentActivity() {
    /** Показывает корень интерфейса; тема следует за темой системы. */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Экран рисуется под системными панелями: при targetSdk 36 это обязательно; отступы делает кит.
        enableEdgeToEdge()
        // Приложение с контейнером зависимостей; флаги запуска должны попасть в него до создания контейнера.
        val app = application as InlyApplication
        app.adoptLaunchOptions(launchOptionsOf(intent))
        // Фабрика ViewModel над контейнером приложения (ручное внедрение, ADR-A03).
        val factory = InlyViewModelFactory.from(app.container)
        // Пересоздание (поворот, тема) повторяет старый интент — просьба ярлыка уже забрана.
        if (savedInstanceState == null) adoptLaunchIntent(intent)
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
            InlyTheme(darkTheme = dark) {
                // Метки TestTags видны в `uiautomator` и отчётах Play как resource-id: проверки по adb без координат.
                AppRoot(factory = factory, modifier = Modifier.semantics { testTagsAsResourceId = true })
            }
        }
    }

    /** Приложение на виду: канал устройства открыт, лента сообщений забирается (блок H). */
    override fun onStart() {
        super.onStart()
        (application as InlyApplication).container.apply {
            inForeground = true
            services.chat.messages.activate()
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

    /** Приложение скрыто: канал закрыт, история записана на диск. */
    override fun onStop() {
        (application as InlyApplication).container.apply {
            inForeground = false
            services.chat.messages.deactivate()
        }
        super.onStop()
    }

    /** Приложение уже открыто, пришёл интент ярлыка, плитки или касания пуша (Activity — `singleTop`). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        adoptLaunchIntent(intent)
    }

    /**
     * Касание пуша засчитывается, а место пуша или ссылки `inly://<место>` ждёт корень интерфейса; код приглашения из
     * ссылки ждёт там же.
     */
    private fun adoptLaunchIntent(intent: Intent?) {
        // Контейнер приложения: флаги запуска уже приняты.
        val container = (application as InlyApplication).container
        PushIntents.tapOf(intent)?.let(container.services.pushTaps::opened)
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
        // Пересоздание (поворот, тема) повторяет интент ссылки; из списка недавних ссылка не работает, как и пуш.
        val fromHistory = intent != null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!fromHistory) PushIntents.linkOf(intent)?.let(container.services.pushTaps::openLink)
        // Ссылка приглашения `https://inly.chat/c/<код>` или `inly://c/<код>`: экран «Добавить в контакты?».
        if (!fromHistory) InviteIntents.codeOf(intent)?.let(container.services.incomingLinks::receive)
    }

    /** Постоянные значения Activity. */
    private companion object {
        /** Прозрачный цвет системных панелей (`0x00000000`): под ними рисует сам интерфейс. */
        const val CLEAR: Int = 0
    }
}

/** Запас на открытие канала устройства после показа экрана, мс. */
private const val CHANNEL_OPEN_DELAY_MS = 3_000L
