/*
 * AppTab.kt
 * Inly Android · App · Навигация
 *
 * Что делает: перечисляет вкладки нижней панели в порядке показа («Чаты · Настройки») и их маршруты.
 * Зачем: вкладки — данные; панель и граф навигации строятся по одному списку, как `AppTab` iOS (ADR-0035 iOS).
 * Связи: MainTabScaffold, AppNavHost; заголовки и иконки — AppTabDisplay; вкладка по месту пуша — `of(PushLink)`.
 * Аналог на iOS — AppTab и AppNavigation.open(PushLink).
 */

package chat.inly.messenger.app.navigation

import chat.inly.messenger.services.push.PushLink

/**
 * Вкладка приложения.
 *
 * @property route маршрут вкладки в графе навигации.
 */
internal enum class AppTab(val route: AppRoute) {
    /** «Чаты» — контакты, сообщения и звонки (блоки D–H паритета с iOS); первой по порядку, как в WhatsApp. */
    CHATS(AppRoute.Chats),

    /** «Настройки». */
    SETTINGS(AppRoute.Settings),
    ;

    /** Вкладка по месту пуша. */
    companion object {
        /**
         * Вкладка, куда ведёт пуш [link]: экранов ассистента, баланса, «Возможностей» и «Памяти» в Inly нет (ADR-025),
         * поэтому их пуши открывают «Чаты»; всё, что живёт в Настройках, открывает Настройки.
         */
        fun of(link: PushLink): AppTab = when (link) {
            PushLink.CAPABILITIES, PushLink.SETTINGS, PushLink.MEMORY -> SETTINGS
            else -> CHATS
        }
    }
}
