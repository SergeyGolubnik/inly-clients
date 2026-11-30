/*
 * InlyBottomBarItem.kt
 * Inly Android · Кит «Sova» · Компоненты · Раскладка
 *
 * Что делает: описывает вкладку нижней панели — иконка и подпись.
 * Зачем: панель получает готовый список вкладок, а не пары значений.
 * Связи: использует InlyBottomBar; список вкладок собирает навигация в :app.
 */

package chat.inly.messenger.designsystem.components.layout

import androidx.compose.runtime.Immutable
import chat.inly.messenger.designsystem.tokens.InlyIcon

/**
 * Вкладка нижней панели.
 *
 * @property icon иконка вкладки.
 * @property label подпись, уже локализована («Разговор», «Перевод», «Баланс»).
 */
@Immutable
public data class InlyBottomBarItem(val icon: InlyIcon, val label: String)
