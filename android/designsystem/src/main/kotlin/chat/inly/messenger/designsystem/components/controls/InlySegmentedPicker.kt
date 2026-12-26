/*
 * InlySegmentedPicker.kt
 * Inly Android · Кит «Sova» · Компоненты · Управление
 *
 * Что делает: сегментированный выбор одного значения из короткого списка.
 * Зачем: режим ассистента, чувствительность микрофона, режим звука перевода выбираются одним и тем же элементом.
 * Связи: используют экраны настроек и перевода; аналог iOS — InlySegmentedPicker.swift.
 */

package chat.inly.messenger.designsystem.components.controls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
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
    // Крупный текст в треть строки не помещается: те же варианты — списком (C-0126).
    if (LocalDensity.current.fontScale > LIST_SCALE) {
        InlyChoiceList(title, options, selected, onSelect, modifier, label)
        return
    }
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

/** Масштаб шрифта, с которого сегменты становятся списком. */
private const val LIST_SCALE = 1.25f

/** Выбор списком: строка на вариант, у выбранного — галочка. [title] — название выбора для TalkBack. */
@Composable
public fun <T> InlyChoiceList(
    title: String,
    options: ImmutableList<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (T) -> String,
) {
    Column(modifier = modifier.selectableGroup().semantics { contentDescription = title }) {
        options.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = InlySize.touchTarget)
                    .selectable(selected = option == selected, role = Role.RadioButton) { onSelect(option) },
                horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InlyText(text = label(option), modifier = Modifier.weight(1f))
                if (option == selected) {
                    InlyIconImage(InlyIcon.CHECKMARK, contentDescription = null, tint = InlyTheme.colors.accent)
                }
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
