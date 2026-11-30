/*
 * AppTabDisplay.kt
 * Inly Android · App · Навигация · Отображение
 *
 * Что делает: даёт каждой вкладке заголовок и иконку кита.
 * Зачем: отображение перечисления — отдельно от модели (.tech/conventions.md §2).
 * Связи: AppTab, MainTabScaffold (InlyBottomBar); строки — :core, иконки — InlyIcon.
 */

package chat.inly.messenger.app.navigation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.tokens.InlyIcon

/** Заголовок вкладки. */
internal fun AppTab.title(): UiText = UiText.Res(
    when (this) {
        AppTab.CHATS -> R.string.chat_list_title
        AppTab.SETTINGS -> R.string.common_screen_settings
    },
)

/** Иконка вкладки. */
internal fun AppTab.icon(): InlyIcon = when (this) {
    AppTab.CHATS -> InlyIcon.TAB_CHATS
    AppTab.SETTINGS -> InlyIcon.SETTINGS
}
