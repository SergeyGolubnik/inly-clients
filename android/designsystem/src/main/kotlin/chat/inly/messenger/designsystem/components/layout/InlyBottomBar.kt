/*
 * InlyBottomBar.kt
 * Inly Android · Кит «Sova» · Компоненты · Раскладка
 *
 * Что делает: нижняя панель вкладок — иконка с подписью у каждой, выбранная выделена акцентом.
 * Зачем: переключение «Чаты» / «Настройки» / «Баланс» — привычная для Android панель в цветах бренда.
 * Связи: вкладки — InlyBottomBarItem; панель ставит навигация в :app; на iOS — системный TabView.
 */

package chat.inly.messenger.designsystem.components.layout

import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlySize
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Нижняя панель вкладок: `selectedIndex` — выбранная вкладка, `onSelect` получает номер нажатой. */
@Composable
public fun InlyBottomBar(
    items: ImmutableList<InlyBottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Палитра темы: выбранная вкладка — акцент, остальные — вторичный цвет.
    val colors = InlyTheme.colors
    NavigationBar(modifier = modifier, containerColor = colors.screenBackground, contentColor = colors.textPrimary) {
        items.forEachIndexed { index, item ->
            NavigationBarItem(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                icon = { InlyIconImage(icon = item.icon, contentDescription = null, size = InlySize.iconLarge) },
                label = { InlyText(text = item.label, style = InlyTheme.typography.caption2Semibold, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.accent,
                    selectedTextColor = colors.accent,
                    indicatorColor = colors.accent.copy(alpha = InlyOpacity.chipFill),
                    unselectedIconColor = colors.textSecondary,
                    unselectedTextColor = colors.textSecondary,
                ),
            )
        }
    }
}

@InlyPreviews
@Composable
private fun InlyBottomBarPreview() {
    // Вкладки образца и выбранная вкладка в состоянии превью.
    val items = persistentListOf(
        InlyBottomBarItem(icon = InlyIcon.TAB_CONVERSATION, label = stringResource(R.string.chat_list_title)),
        InlyBottomBarItem(icon = InlyIcon.SETTINGS, label = stringResource(R.string.common_screen_settings)),
        InlyBottomBarItem(icon = InlyIcon.TAB_BALANCE, label = stringResource(R.string.common_balance_title)),
    )
    var selected by remember { mutableIntStateOf(0) }
    InlyTheme {
        InlyBottomBar(items = items, selectedIndex = selected, onSelect = { selected = it })
    }
}
