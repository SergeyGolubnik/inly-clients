/*
 * MainTabScaffold.kt
 * Inly Android · App · Корень интерфейса
 *
 * Что делает: вкладки приложения — граф навигации и нижняя панель из кита; нажатие на вкладку переключает
 * маршрут и сохраняет состояние остальных вкладок; место может попросить и корень (касание пуша) — вкладку.
 * Зачем: одна панель и один контроллер навигации на приложение; выбранная вкладка выводится из текущего маршрута,
 * а не хранится отдельно. Просьба корня — разовое событие: после перехода экран её гасит (ADR-A04).
 * Связи: AppRoot, AppNavHost, AppTab и его Display, InlyBottomBar. Аналог на iOS — MainTabView.swift и
 * AppNavigation.open.
 */

package chat.inly.messenger.app.root

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import chat.inly.messenger.app.entry.GroupLinkInbox
import chat.inly.messenger.app.navigation.AppNavHost
import chat.inly.messenger.app.navigation.AppRoute
import chat.inly.messenger.app.navigation.AppTab
import chat.inly.messenger.app.navigation.ContactSheets
import chat.inly.messenger.app.navigation.SettingsNavigation
import chat.inly.messenger.app.navigation.icon
import chat.inly.messenger.app.navigation.title
import chat.inly.messenger.designsystem.components.layout.InlyBottomBar
import chat.inly.messenger.designsystem.components.layout.InlyBottomBarItem
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.services.push.PushLink
import kotlinx.collections.immutable.toImmutableList

/**
 * Вкладки приложения: экраны сверху, панель снизу; экраны — слоты [chats] и [settings], инструкция [guide] (без
 * панели); [requestedLink] — место пуша, которое просит корень (гасит его [onTabRequestHandled]).
 */
@Composable
internal fun MainTabScaffold(
    modifier: Modifier = Modifier,
    requestedLink: PushLink? = null,
    requestedInviteCode: String? = null,
    requestsShare: Boolean = false,
    requestedChat: String? = null,
    onChatHandled: () -> Unit = {},
    requestedCall: String? = null,
    onCallHandled: () -> Unit = {},
    onTabRequestHandled: () -> Unit = {},
    onInviteCodeHandled: () -> Unit = {},
    chats: @Composable (
        openInvite: () -> Unit,
        openContact: (String) -> Unit,
        callByLink: () -> Unit,
        openMessage: (contactId: String, messageId: String) -> Unit,
        openNewGroup: () -> Unit,
        openSos: () -> Unit,
    ) -> Unit = { _, _, _, _, _, _ -> },
    settings: @Composable (navigation: SettingsNavigation) -> Unit = {},
    guide: @Composable (onDone: () -> Unit) -> Unit = {},
    sheets: ContactSheets = ContactSheets(),
    ongoingCall: OngoingCall? = null,
) {
    // Контроллер навигации вкладок: переживает поворот экрана.
    val navController = rememberNavController()
    // Текущая запись навигации: по её маршруту выбирается вкладка в панели.
    val backStackEntry by navController.currentBackStackEntryAsState()
    // Текущий экран графа.
    val destination = backStackEntry?.destination
    // Номер выбранной вкладки.
    val selectedIndex = selectedTabIndex(destination)
    // Инструкция, приглашение, карточка контакта, «Заблокированные» и ссылка занимают весь экран, как листы на iOS:
    // панели вкладок под ними нет.
    val showsBar = SHEET_ROUTES.none { route -> destination?.hasRoute(route) == true }
    // Пункты панели: иконка и заголовок на текущем языке.
    val items = AppTab.entries
        .map { tab -> InlyBottomBarItem(icon = tab.icon(), label = tab.title().resolve()) }
        .toImmutableList()
    // Переход на вкладку: вкладки не копятся в стеке — «Назад» с любой возвращает на первую и выходит.
    val openTab: (AppTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    // Просьбы корня: место пуша, ссылка приглашения, присланное содержимое.
    NavigationRequests(
        navController = navController,
        openTab = openTab,
        requestedLink = requestedLink,
        requestedInviteCode = requestedInviteCode,
        requestsShare = requestsShare,
        requestedChat = requestedChat,
        onChatHandled = onChatHandled,
        requestedCall = requestedCall,
        onCallHandled = onCallHandled,
        onTabRequestHandled = onTabRequestHandled,
        onInviteCodeHandled = onInviteCodeHandled,
    )
    Column(modifier = modifier.fillMaxSize()) {
        // Идёт звонок — плашка «вернуться» (C-0039); она сама занимает строку состояния, экран под ней — нет.
        OngoingCallBanner(call = ongoingCall)
        AppNavHost(
            navController = navController,
            chats = chats,
            settings = settings,
            guide = guide,
            sheets = sheets,
            // Низ экрана занят панелью вкладок: отступ от системной панели навигации делает она, а не экран; без
            // панели (инструкция) отступ делает сам экран.
            modifier = Modifier
                .weight(1f)
                .then(if (ongoingCall != null) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier)
                .then(if (showsBar) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
        )
        if (showsBar) {
            InlyBottomBar(
                items = items,
                selectedIndex = selectedIndex,
                onSelect = { index -> openTab(AppTab.entries[index]) },
            )
        }
    }
}

/**
 * Просьбы корня к навигации: место пуша ([requestedLink]) — вкладка; ссылка приглашения ([requestedInviteCode]) — экран
 * «Добавить в контакты?»; ссылка группы (GroupLinkInbox) — вступление в группу; присланное другим приложением
 * ([requestsShare]) — выбор получателя; чат по касанию уведомления сообщения ([requestedChat]) — вкладка «Чаты» и
 * чат поверх неё. Каждый переход один раз, затем просьба гаснет.
 */
@Composable
private fun NavigationRequests(
    navController: NavHostController,
    openTab: (AppTab) -> Unit,
    requestedLink: PushLink?,
    requestedInviteCode: String?,
    requestsShare: Boolean,
    requestedChat: String?,
    onChatHandled: () -> Unit,
    requestedCall: String?,
    onCallHandled: () -> Unit,
    onTabRequestHandled: () -> Unit,
    onInviteCodeHandled: () -> Unit,
) {
    LaunchedEffect(requestedLink) {
        val link = requestedLink ?: return@LaunchedEffect // место, которое просят
        openTab(AppTab.of(link))
        onTabRequestHandled()
    }
    LaunchedEffect(requestedInviteCode) {
        val code = requestedInviteCode ?: return@LaunchedEffect // код, который открыли
        navController.navigate(AppRoute.IncomingLink(code)) { launchSingleTop = true }
        onInviteCodeHandled()
    }
    // Код ссылки группы `https://inly.chat/g/<код>`: экран вступления в группу.
    val groupCode by GroupLinkInbox.code.collectAsState()
    LaunchedEffect(groupCode) {
        val code = groupCode ?: return@LaunchedEffect // код ссылки группы, которую открыли
        navController.navigate(AppRoute.GroupJoin(code)) { launchSingleTop = true }
        GroupLinkInbox.clear()
    }
    LaunchedEffect(requestedChat) {
        val contactId = requestedChat ?: return@LaunchedEffect // чат, который просят открыть
        navController.openRequestedChat(contactId)
        onChatHandled()
    }
    LaunchedEffect(requestedCall) {
        val contactId = requestedCall ?: return@LaunchedEffect // контакт, которому звонят из Контактов телефона
        openTab(AppTab.CHATS)
        navController.navigate(AppRoute.CallSetup(contactId)) { launchSingleTop = true }
        onCallHandled()
    }
    LaunchedEffect(requestsShare) {
        if (requestsShare) navController.navigate(AppRoute.Share) { launchSingleTop = true }
    }
}

/** Уведомление адресовано конкретному чату. Восстановление вкладки с singleTop оставляет модель прежнего чата. */
private fun NavHostController.openRequestedChat(contactId: String) {
    // Повторное касание в том же чате сохраняет позицию прокрутки и ввод.
    val current = currentBackStackEntry
    if (current?.destination?.hasRoute<AppRoute.Chat>() == true &&
        current.toRoute<AppRoute.Chat>().contactId == contactId
    ) {
        return
    }
    // Другая группа или контакт получают новую запись со своим ViewModelStore. Назад ведёт к списку.
    navigate(AppRoute.Chat(contactId)) { popUpTo<AppRoute.Chats>() }
}

/**
 * Номер вкладки панели для экрана [destination]: экраны из Настроек — вкладка Настроек; пока граф не готов — первая.
 */
/** Маршруты, которые закрывают панель вкладок целиком. */
private val SHEET_ROUTES = listOf(
    AppRoute.Guide::class,
    AppRoute.Invite::class,
    AppRoute.Contact::class,
    AppRoute.Chat::class,
    AppRoute.Share::class,
    AppRoute.CallSetup::class,
    AppRoute.Blocked::class,
    AppRoute.ChatPrivacy::class,
    AppRoute.Storage::class,
    AppRoute.LinkedDevices::class,
    AppRoute.Sos::class,
    AppRoute.Transfer::class,
    AppRoute.IncomingLink::class,
    AppRoute.GroupCreate::class,
    AppRoute.GroupInfo::class,
    AppRoute.GroupJoin::class,
)

/** Экраны, которые открываются из Настроек: подсвечена вкладка Настроек. */
private val SETTINGS_ROUTES = listOf(
    AppRoute.Guide::class,
    AppRoute.Blocked::class,
    AppRoute.ChatPrivacy::class,
    AppRoute.Storage::class,
    AppRoute.LinkedDevices::class,
    AppRoute.Transfer::class,
)

/** Экраны контактов: подсвечена вкладка «Чаты». */
private val CHATS_ROUTES = listOf(
    AppRoute.Invite::class,
    AppRoute.Contact::class,
    AppRoute.Chat::class,
    AppRoute.Share::class,
    AppRoute.CallSetup::class,
    AppRoute.IncomingLink::class,
    AppRoute.GroupCreate::class,
    AppRoute.GroupInfo::class,
    AppRoute.GroupJoin::class,
)

/** Номер вкладки панели для текущего экрана [destination]: экраны из Настроек и «Чатов» подсвечивают свою вкладку. */
private fun selectedTabIndex(destination: NavDestination?): Int {
    if (destination == null) return 0
    if (SETTINGS_ROUTES.any { route -> destination.hasRoute(route) }) return AppTab.SETTINGS.ordinal
    if (CHATS_ROUTES.any { route -> destination.hasRoute(route) }) return AppTab.CHATS.ordinal
    return AppTab.entries.indexOfFirst { tab -> destination.hasRoute(tab.route::class) }.coerceAtLeast(0)
}

@InlyPreviews
@Composable
private fun MainTabScaffoldPreview() {
    InlyTheme {
        MainTabScaffold()
    }
}
