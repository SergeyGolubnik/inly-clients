/*
 * InlyCheckRow.kt
 * Inly Android · Кит · Компоненты · Управление
 *
 * Что делает: строка с флажком и произвольным по длине названием.
 * Зачем: для отметки достаточно нажать в любом месте строки. TalkBack читает одну цель с её состоянием.
 * Связи: InlyTheme, ChatShoppingSheet.
 */

package chat.inly.messenger.designsystem.components.controls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Строка списка дел с отметкой и зачёркиванием выполненного. */
@Composable
public fun InlyCheckRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Палитра темы для обеих отметок.
    val colors = InlyTheme.colors
    Row(
        modifier = modifier
            .heightIn(min = InlySize.formRow)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(vertical = InlySpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(checkedColor = colors.accent, checkmarkColor = colors.onAccent),
        )
        InlyText(
            text = title,
            color = if (checked) colors.textSecondary else colors.textPrimary,
            style = InlyTheme.typography.body.copy(textDecoration = if (checked) TextDecoration.LineThrough else null),
        )
    }
}

@InlyPreviews
@Composable
private fun InlyCheckRowPreview() {
    InlyPreviewSurface {
        InlyCheckRow(title = stringResource(R.string.chat_shopping_hint), checked = true, onCheckedChange = {})
    }
}
