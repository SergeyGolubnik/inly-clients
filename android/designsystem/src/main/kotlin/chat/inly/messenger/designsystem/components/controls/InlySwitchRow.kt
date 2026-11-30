/*
 * InlySwitchRow.kt
 * Inly Android · Кит «Sova» · Компоненты · Управление
 *
 * Что делает: строка с переключателем — название, необязательное пояснение и переключатель справа; нажимается
 * вся строка.
 * Зачем: настройки и возможности включаются одинаково; у строки одна подпись для TalkBack и зона нажатия во всю
 * ширину.
 * Связи: используют экраны настроек и возможностей; на iOS — системный `Toggle` в форме.
 */

package chat.inly.messenger.designsystem.components.controls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Строка с переключателем. Тексты уже локализованы; `subtitle` — пояснение под названием. */
@Composable
public fun InlySwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    // Палитра темы: включённый переключатель — акцент.
    val colors = InlyTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.formRow)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = InlySpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs)) {
            InlyText(text = title)
            if (subtitle != null) {
                InlyHintText(text = subtitle)
            }
        }
        // Нажатие обрабатывает строка целиком: у самого переключателя обработчика нет.
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.controlFill,
                uncheckedBorderColor = colors.surfaceCardStroke,
            ),
        )
    }
}

@InlyPreviews
@Composable
private fun InlySwitchRowPreview() {
    // Положение переключателя образца.
    var checked by remember { mutableStateOf(true) }
    InlyPreviewSurface {
        InlySwitchRow(
            title = stringResource(R.string.settings_notifications_tips),
            checked = checked,
            onCheckedChange = { checked = it },
            subtitle = stringResource(R.string.settings_notifications_footer),
        )
        InlySwitchRow(
            title = stringResource(R.string.settings_appearance_header),
            checked = false,
            onCheckedChange = {},
        )
    }
}
