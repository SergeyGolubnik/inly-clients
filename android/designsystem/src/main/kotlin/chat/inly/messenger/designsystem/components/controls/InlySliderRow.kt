/*
 * InlySliderRow.kt
 * Inly Android · Кит «Sova» · Компоненты · Управление
 *
 * Что делает: строка с ползунком — иконка и название сверху, ползунок во всю ширину, необязательное пояснение под ним.
 * Зачем: громкость голоса собеседника под переводом (Настройки → «Звонки») меняется плавно, как `Slider` в форме iOS;
 * у ползунка подпись для TalkBack — название строки.
 * Связи: используют экраны настроек (:features); цвета — InlyTheme.
 */

package chat.inly.messenger.designsystem.components.controls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Строка с ползунком. Тексты уже локализованы; [value] — текущее значение в [valueRange], [onValueChange] получает
 * новое; [subtitle] — пояснение под ползунком.
 */
@Composable
public fun InlySliderRow(
    title: String,
    icon: InlyIcon,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    // Палитра темы: ползунок — акцент.
    val colors = InlyTheme.colors
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InlyIconImage(icon = icon, contentDescription = null, tint = colors.accent)
            InlyText(text = title)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = title },
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.controlFill,
            ),
        )
        if (subtitle != null) InlyHintText(text = subtitle)
    }
}

/** Значение образца ползунка. */
private const val PREVIEW_VALUE = 0.12f

/** Верхняя граница образца ползунка. */
private const val PREVIEW_MAX = 0.5f

@InlyPreviews
@Composable
private fun InlySliderRowPreview() {
    // Положение ползунка образца.
    var value by remember { mutableFloatStateOf(PREVIEW_VALUE) }
    InlyPreviewSurface {
        InlySliderRow(
            title = stringResource(R.string.settings_appearance_header),
            icon = InlyIcon.SPEAKER,
            value = value,
            valueRange = 0f..PREVIEW_MAX,
            onValueChange = { value = it },
            subtitle = stringResource(R.string.settings_appearance_system_title),
        )
    }
}
