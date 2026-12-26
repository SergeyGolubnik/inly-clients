/*
 * InlyDropdownMenu.kt
 * Inly Android · Кит · Управление
 *
 * Что делает: выпадающее меню кита: пункты с галочкой у выбранного, цвета и шрифт темы Sova.
 * Зачем: аналог SwiftUI `Menu` — выбор пункта в строке настроек и «Пожаловаться» по долгому нажатию на сообщение;
 * Material 3 живёт только в ките (§6).
 * Связи: InlyMenuItem, InlyPickerRow, InlyTheme; пользуются строки настроек и экраны чатов.
 */

package chat.inly.messenger.designsystem.components.controls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyReadingWindow
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Выпадающее меню [items] у содержимого, рядом с которым оно стоит; видно, пока [expanded]. Выбор пункта или
 * касание вне меню вызывают [onDismiss], а выбор — ещё и действие пункта.
 */
@Composable
public fun InlyDropdownMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    items: ImmutableList<InlyMenuItem>,
    modifier: Modifier = Modifier,
) {
    // Палитра темы: фон меню — поверхность карточки, текст — основной.
    val colors = InlyTheme.colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = modifier,
        containerColor = colors.surfaceCard,
    ) {
        InlyReadingWindow {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { InlyText(text = item.title, color = colors.textPrimary) },
                    onClick = {
                        onDismiss()
                        item.onClick()
                    },
                    leadingIcon = {
                        // Место галочки есть у всех пунктов: подписи стоят ровно.
                        Box(modifier = Modifier.size(InlySize.icon)) {
                            if (item.checked) {
                                InlyIconImage(InlyIcon.CHECKMARK, contentDescription = null, tint = colors.accent)
                            }
                        }
                    },
                    colors = MenuDefaults.itemColors(textColor = colors.textPrimary),
                )
            }
        }
    }
}

@InlyPreviews
@Composable
private fun InlyDropdownMenuPreview() {
    InlyPreviewSurface {
        InlyDropdownMenu(
            expanded = true,
            onDismiss = {},
            items = persistentListOf(
                InlyMenuItem(title = stringResource(R.string.common_speaker_you), onClick = {}, checked = true),
                InlyMenuItem(title = stringResource(R.string.common_speaker_other), onClick = {}),
            ),
        )
    }
}
