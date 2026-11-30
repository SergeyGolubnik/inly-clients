/*
 * InlyPickerRow.kt
 * Inly Android · Кит «Sova» · Компоненты · Управление
 *
 * Что делает: строка формы с выбором из списка: иконка, подпись, текущее значение справа; нажатие открывает меню
 * с галочкой у выбранного.
 * Зачем: аналог `Picker` в форме iOS (навигатор, мессенджер на экране «Возможности»); меню — InlyDropdownMenu.
 * Связи: используют экраны (`:features`); пункты — InlyMenuItem.
 */

package chat.inly.messenger.designsystem.components.controls

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/** Строка выбора: [value] — подпись выбранного, [items] — пункты меню (выбранный — с `checked`). */
@Composable
public fun InlyPickerRow(
    title: String,
    icon: InlyIcon,
    value: String,
    items: ImmutableList<InlyMenuItem>,
    modifier: Modifier = Modifier,
) {
    // Меню открыто.
    var expanded by remember { mutableStateOf(false) }
    // Палитра темы.
    val colors = InlyTheme.colors
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = InlySize.formRow)
                .clickable(role = Role.DropdownList) { expanded = true },
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InlyIconImage(icon = icon, contentDescription = null, tint = colors.accent)
            InlyText(text = title, modifier = Modifier.weight(1f))
            InlyText(text = value, color = colors.textSecondary, maxLines = 1)
            InlyIconImage(icon = InlyIcon.CHEVRON, contentDescription = null, tint = colors.textSecondary)
        }
        InlyDropdownMenu(
            expanded = expanded,
            onDismiss = { expanded = false },
            items = items.map { item ->
                item.copy(
                    onClick = {
                        expanded = false
                        item.onClick()
                    },
                )
            }.toImmutableList(),
        )
    }
}

@InlyPreviews
@Composable
private fun InlyPickerRowPreview() {
    // Подписи пунктов.
    val automatic = stringResource(R.string.settings_appearance_system_title)
    InlyPreviewSurface {
        InlyPickerRow(
            title = stringResource(R.string.settings_appearance_header),
            icon = InlyIcon.DIRECTIONS,
            value = automatic,
            items = persistentListOf(
                InlyMenuItem(title = automatic, onClick = {}, checked = true),
                InlyMenuItem(title = stringResource(R.string.settings_appearance_dark_title), onClick = {}),
            ),
        )
    }
}
