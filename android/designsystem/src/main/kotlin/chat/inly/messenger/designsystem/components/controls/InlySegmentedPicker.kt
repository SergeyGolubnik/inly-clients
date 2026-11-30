/*
 * InlySegmentedPicker.kt
 * Inly Android · Кит «Sova» · Компоненты · Управление
 *
 * Что делает: сегментированный выбор одного значения из короткого списка.
 * Зачем: режим ассистента, чувствительность микрофона, режим звука перевода выбираются одним и тем же элементом.
 * Связи: используют экраны настроек и перевода; аналог iOS — InlySegmentedPicker.swift.
 */

package chat.inly.messenger.designsystem.components.controls

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Сегментированный выбор. `title` — название выбора для TalkBack, уже локализовано; `label` отдаёт подпись
 * варианта (из строк).
 */
@Composable
public fun <T> InlySegmentedPicker(
    title: String,
    options: ImmutableList<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (T) -> String,
) {
    // Палитра темы: выбранный сегмент — полупрозрачный акцент, остальные — без заливки.
    val colors = InlyTheme.colors
    SingleChoiceSegmentedButtonRow(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = title },
    ) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = colors.accent.copy(alpha = InlyOpacity.chipFill),
                    activeContentColor = colors.accent,
                    activeBorderColor = colors.surfaceCardStroke,
                    inactiveContainerColor = Color.Transparent,
                    inactiveContentColor = colors.textPrimary,
                    inactiveBorderColor = colors.surfaceCardStroke,
                ),
                icon = {},
            ) {
                InlyText(text = label(option), style = InlyTheme.typography.subheadline, maxLines = 1)
            }
        }
    }
}

@InlyPreviews
@Composable
private fun InlySegmentedPickerPreview() {
    // Варианты образца — идентификаторы строк; выбранный хранится в состоянии превью.
    val options = persistentListOf(
        R.string.settings_appearance_system_title,
        R.string.settings_appearance_light_title,
        R.string.settings_appearance_dark_title,
    )
    var selected by remember { mutableIntStateOf(options.first()) }
    InlyPreviewSurface {
        InlySegmentedPicker(
            title = stringResource(R.string.settings_appearance_picker),
            options = options,
            selected = selected,
            onSelect = { selected = it },
        ) { option -> stringResource(option) }
    }
}
