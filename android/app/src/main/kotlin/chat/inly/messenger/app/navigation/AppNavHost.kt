/*
 * AppNavHost.kt
 * Inly Android · App · Навигация
 *
 * Что делает: граф навигации приложения: по маршруту показывает экран вкладки, экран из Настроек или экран «Общения».
 * Зачем: фичи не знают друг о друге — переходы между ними живут здесь (.tech/conventions.md §1). Экраны вкладок
 * приходят слотами из AppRoot: граф превьюится без ViewModel.
 * Связи: MainTabScaffold (контроллер и панель, слоты экранов), AppRoute.
 */

package chat.inly.messenger.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.communication.chat.ChatShare
import chat.inly.messenger.models.groups.GroupChat

/**
 * Граф навигации: вкладки [chats] и [settings], инструкция [guide] и экраны «Общения»; из Настроек — «Заблокированные»,
 * «Проверка связи», «Конфиденциальность» и «Данные и хранилище». «Готово», «Начать» и «Назад» возвращают на шаг назад.
 */
@Composable
internal fun AppNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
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
) {
    NavHost(navController = navController, startDestination = AppRoute.Chats, modifier = modifier) {
        composable<AppRoute.Chats> {
            chats(
                { navController.navigate(AppRoute.Invite) { launchSingleTop = true } },
                { id -> navController.navigate(AppRoute.Chat(id)) { launchSingleTop = true } },
                { navController.navigate(AppRoute.CallSetup()) { launchSingleTop = true } },
                { contactId, messageId ->
                    // Чат сразу на найденном сообщении (C-0045).
                    navController.navigate(AppRoute.Chat(contactId, messageId = messageId)) { launchSingleTop = true }
                },
                // Создание группы (C-0051).
                { navController.navigate(AppRoute.GroupCreate) { launchSingleTop = true } },
                { navController.navigate(AppRoute.Sos) { launchSingleTop = true } },
            )
        }
        composable<AppRoute.Settings> {
            settings(
                SettingsNavigation(
                    openGuide = { navController.navigate(AppRoute.Guide) { launchSingleTop = true } },
                    openBlocked = { navController.navigate(AppRoute.Blocked) { launchSingleTop = true } },
                    openPrivacy = { navController.navigate(AppRoute.ChatPrivacy) { launchSingleTop = true } },
                    openStorage = { navController.navigate(AppRoute.Storage) { launchSingleTop = true } },
                    openLinkedDevices = {
                        navController.navigate(AppRoute.LinkedDevices) { launchSingleTop = true }
                    },
                    openSos = { navController.navigate(AppRoute.Sos) { launchSingleTop = true } },
                    openTransfer = {
                        navController.navigate(AppRoute.Transfer) { launchSingleTop = true }
                    },
                ),
            )
        }
        composable<AppRoute.Guide> {
            guide { navController.popBackStack() }
        }
        communicationRoutes(navController, sheets)
    }
}

/** Экраны этого телефона: SOS (C-0117), связанные устройства и перенос. */
private fun NavGraphBuilder.deviceRoutes(navController: NavHostController, sheets: ContactSheets) {
    composable<AppRoute.LinkedDevices> {
        sheets.linkedDevices { navController.popBackStack() }
    }
    composable<AppRoute.Sos> {
        sheets.sos { navController.popBackStack() }
    }
    composable<AppRoute.Transfer> {
        sheets.transfer { navController.popBackStack() }
    }
}

/** Экраны «Общения» поверх вкладок: приглашение, карточка, набор звонка, «Заблокированные», ссылка. */
private fun NavGraphBuilder.communicationRoutes(
    navController: NavHostController,
    sheets: ContactSheets,
) {
    composable<AppRoute.Invite> {
        sheets.invite { navController.popBackStack() }
    }
    composable<AppRoute.Contact> {
        sheets.contact(
            { navController.popBackStack() },
            { id -> navController.navigate(AppRoute.CallSetup(id)) { launchSingleTop = true } },
        )
    }
    composable<AppRoute.Share> {
        sheets.share(
            { navController.popBackStack() },
            { id, share ->
                navController.popBackStack()
                // Чат с присланным содержимым.
                val chat = AppRoute.Chat(id, share.text, share.uris, share.mimes)
                navController.navigate(chat) { launchSingleTop = true }
            },
        )
    }
    composable<AppRoute.Chat> { entry ->
        // Присланное другим приложением, если чат открыт из выбора получателя.
        val route = entry.toRoute<AppRoute.Chat>()
        sheets.chat(
            { navController.popBackStack() },
            { id ->
                // Шапка чата группы открывает «Инфо о группе», личного чата — карточку контакта.
                val target = GroupChat.groupId(id)?.let { groupId -> AppRoute.GroupInfo(groupId) }
                    ?: AppRoute.Contact(id)
                navController.navigate(target) { launchSingleTop = true }
            },
            { id -> navController.navigate(AppRoute.CallSetup(id)) { launchSingleTop = true } },
            ChatShare(route.shareText, route.shareUris, route.shareMimes),
            // Сообщение из поиска по всем чатам (C-0045); `null` — обычный вход.
            route.messageId,
        )
    }
    composable<AppRoute.CallSetup> {
        sheets.callSetup { navController.popBackStack() }
    }
    composable<AppRoute.Blocked> {
        sheets.blocked { navController.popBackStack() }
    }
    composable<AppRoute.ChatPrivacy> {
        sheets.privacy { navController.popBackStack() }
    }
    composable<AppRoute.Storage> {
        sheets.storage { navController.popBackStack() }
    }
    deviceRoutes(navController, sheets)
    composable<AppRoute.IncomingLink> {
        sheets.incomingLink { navController.popBackStack() }
    }
    groupRoutes(navController, sheets)
}

/** Экраны групп (C-0051): создание, «Инфо о группе» и вступление по ссылке. */
private fun NavGraphBuilder.groupRoutes(navController: NavHostController, sheets: ContactSheets) {
    composable<AppRoute.GroupCreate> {
        sheets.groupCreate(
            { navController.popBackStack() },
            { chatKey ->
                // Чат созданной группы (C-0051): ключ чата группы — `g:<id>`.
                navController.popBackStack()
                navController.navigate(AppRoute.Chat(chatKey)) { launchSingleTop = true }
            },
        )
    }
    composable<AppRoute.GroupInfo> {
        sheets.groupInfo { navController.popBackStack() }
    }
    composable<AppRoute.GroupJoin> {
        sheets.groupJoin(
            { navController.popBackStack() },
            { chatKey ->
                // Чат группы, в которую вступили по ссылке (C-0051).
                navController.popBackStack()
                navController.navigate(AppRoute.Chat(chatKey)) { launchSingleTop = true }
            },
        )
    }
}

@InlyPreviews
@Composable
private fun AppNavHostPreview() {
    InlyTheme {
        AppNavHost(navController = rememberNavController())
    }
}
