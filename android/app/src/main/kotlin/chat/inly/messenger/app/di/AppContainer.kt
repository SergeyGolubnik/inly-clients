/*
 * AppContainer.kt
 * Inly Android · App · Корень композиции
 *
 * Что делает: один раз собирает граф сервисов и общие зависимости приложения: диспетчеры, часы, область приложения и
 * режим (боевой сервер или заглушка).
 * Зачем: ручное внедрение зависимостей без фреймворка (ADR-A03): те же режимы и та же простота, что на iOS.
 * Связи: создаёт InlyApplication; отдаёт зависимости Activity и InlyViewModelFactory; при создании запускает
 * звонки и пуши.
 */

package chat.inly.messenger.app.di

import android.content.Context
import chat.inly.messenger.app.call.CallCoordinator
import chat.inly.messenger.app.call.CallPushHandler
import chat.inly.messenger.app.call.TelecomCallSystem
import chat.inly.messenger.app.location.LiveLocationHost
import chat.inly.messenger.app.lock.BiometricGate
import chat.inly.messenger.app.messages.ChatOpenInbox
import chat.inly.messenger.app.messages.MessagePushHandler
import chat.inly.messenger.app.messages.MessagesPresence
import chat.inly.messenger.app.share.ShareInbox
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.core.contracts.LaunchOptions
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.core.util.DefaultDispatcherProvider
import chat.inly.messenger.core.util.DispatcherProvider
import chat.inly.messenger.core.util.MonotonicClock
import chat.inly.messenger.services.ServicesConfig
import chat.inly.messenger.services.ServicesGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

/**
 * Контейнер зависимостей приложения.
 *
 * @param context контекст приложения.
 * @param launchOptions отладочные флаги запуска; в магазинной сборке их нет.
 */
class AppContainer(context: Context, launchOptions: LaunchOptions = LaunchOptions.NONE) {
    /** Диспетчеры корутин. */
    val dispatchers: DispatcherProvider = DefaultDispatcherProvider()

    /** Монотонные часы. */
    val clock: Clock = MonotonicClock()

    /** Область приложения: живёт до конца процесса; сбой одной задачи не отменяет остальные. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + dispatchers.default)

    /** Режим приложения: боевой сервер или заглушка по флагу запуска. */
    val mode: AppMode =
        if (launchOptions.isPresent(LaunchOption.STUB_BACKEND)) AppMode.STUBBED_BACKEND else AppMode.LIVE

    /** Системный звонок (Telecom): гарнитура, Bluetooth-кнопка и входящий сотовый работают со звонком как с телефонным.
     * */
    private val callSystem: TelecomCallSystem = TelecomCallSystem(context.applicationContext)

    /** Отпечаток или лицо для экрана блокировки (C-0047). */
    val biometric: BiometricGate = BiometricGate(context.applicationContext)

    /** Граф сервисов: наружу — только интерфейсы (ADR-A10). */
    val services: ServicesGraph = ServicesGraph(
        context,
        ServicesConfig(
            dispatchers = dispatchers,
            clock = clock,
            scope = appScope,
            mode = mode.servicesMode,
            launchOptions = launchOptions,
            callSystem = callSystem,
        ),
    )

    /** Область звонков: главный диспетчер — уведомления, окна и сервис трогаются с главного потока. */
    private val callScope: CoroutineScope = appScope + dispatchers.main

    /** Пуши звонка: входящий, пропущенный; их присылает FCM и сервер-заглушка. */
    val callPush: CallPushHandler = CallPushHandler(
        context = context.applicationContext,
        calls = services.calls,
        preferences = services.communicationPrefs,
        scope = callScope,
    )

    /** Звон и системный вызов групповых звонков (C-0071). */
    val groupCallRinger: chat.inly.messenger.app.call.GroupCallRinger = chat.inly.messenger.app.call.GroupCallRinger(
        context = context.applicationContext,
        calls = services.calls,
        groupCalls = { services.groupCalls },
        callSystem = callSystem,
        groupTitle = { id -> services.chat.groups?.groups?.value?.firstOrNull { it.group.id == id }?.group?.title },
        scope = callScope,
        journal = services.chat.calls,
    )

    /** Присланное другими приложениями («Поделиться») до выбора получателя. */
    val shareInbox: ShareInbox = ShareInbox()

    /** Просьба «открыть чат» от касания уведомления сообщения: забирает корень интерфейса. */
    val chatOpenInbox: ChatOpenInbox = ChatOpenInbox()

    /** Просьба «позвонить» из карточки контакта телефона (C-0018): забирает корень интерфейса. */
    val callOpenInbox: ChatOpenInbox = ChatOpenInbox()

    /** Записи Inly в Контактах телефона (C-0018, ADR-042). */
    val phoneContacts: chat.inly.messenger.app.contacts.PhoneContacts =
        chat.inly.messenger.app.contacts.PhoneContacts(context.applicationContext)

    /** Имена и фото связанных карточек телефонной книги (C-0018, ADR-043). */
    val phoneBook: chat.inly.messenger.app.contacts.PhoneBookSync =
        chat.inly.messenger.app.contacts.PhoneBookSync(phoneContacts, services.communicationPrefs, services.avatars)
            .also { sync -> appScope.launch { sync.refresh() } }

    /** Приложение на виду (между `onStart` и `onStop` окна): пуш сообщения тогда не показывает уведомление. */
    @Volatile
    var inForeground: Boolean = false

    /**
     * Канал устройства и лента (ERR-0123): пока на экране окно приложения или идёт групповой звонок. Окна сообщают о
     * себе из `onStart`/`onStop` (главный поток), звонок — подпиской ниже.
     */
    val messagesPresence: MessagesPresence = MessagesPresence(
        activate = { services.chat.messages.activate() },
        deactivate = { services.chat.messages.deactivate() },
    )

    /** Пуши сообщений: забирают ленту, а при скрытом приложении показывают уведомление (группе — с её названием). */
    val messagePush: MessagePushHandler = MessagePushHandler(
        context = context.applicationContext,
        messages = services.chat.messages,
        preferences = services.communicationPrefs,
        groupTitle = { groupId ->
            services.chat.groups?.groups?.value
                ?.firstOrNull { it.group.id.equals(groupId, ignoreCase = true) }
                ?.group?.title
        },
        scope = appScope,
        isForeground = { inForeground },
        channels = services.chat.channels,
    )

    /** Напоминания календаря групп (C-0115): будильник и уведомления этого телефона. */
    val calendarReminders: chat.inly.messenger.app.calendar.CalendarReminders =
        chat.inly.messenger.app.calendar.CalendarReminders(
            context = context.applicationContext,
            planner = chat.inly.messenger.services.messages.ReminderPlanner(
                chat = services.chat,
                now = { java.time.Instant.now().epochSecond },
            ),
            scope = appScope,
        )

    /** Наблюдатель звонка: уведомление входящего, сервис и окно звонка. */
    private val callCoordinator: CallCoordinator = CallCoordinator(
        context = context.applicationContext,
        calls = services.calls,
        preferences = services.communicationPrefs,
        scope = callScope,
    )

    /** Служба геопозиции: идёт, пока есть трансляции (C-0118). */
    val liveLocation: LiveLocationHost = LiveLocationHost(context.applicationContext, services.chat.location)

    init {
        if (mode == AppMode.STUBBED_BACKEND) AppLog.note("режим: сервер-заглушка, боевой сервер не используется")
        // Звонки: окно, сервис и уведомления идут за состоянием звонка.
        callCoordinator.start()
        liveLocation.start(callScope)
        // Групповые звонки (C-0071): системный вызов и сервис идут за состоянием звонка.
        groupCallRinger.start()
        // Свёрнутый групповой звонок держит канал: ключи новичков и кадры состава идут по нему (ERR-0123).
        callScope.launch {
            services.groupCalls.state
                .map { it.busy }
                .distinctUntilChanged()
                .collect(messagesPresence::groupCall)
        }
        calendarReminders.start()
        // Пуши: согласие и разрешение с диска, адрес FCM и профиль на сервер (Фаза 6).
        services.push.start()
    }
}
