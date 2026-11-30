/*
 * InlyKeyValueRow.kt
 * Inly Android · Кит «Sova» · Компоненты · Текст
 *
 * Что делает: строка «ключ — значение»: подпись слева вторичным цветом, значение справа.
 * Зачем: сведения карточки (подключение, звук, баланс) выровнены одинаково.
 * Связи: используют карточки маршрута и настроек; аналог iOS — InlyKeyValueRow.swift.
 */

package chat.inly.messenger.designsystem.components.text

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Строка «ключ — значение». Обе строки готовы у вызывающего: `key` локализован, `value` — как есть (например,
 * имя устройства). Длинное значение переносится и прижато к правому краю.
 */
@Composable
public fun InlyKeyValueRow(key: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.keyValueGap),
        verticalAlignment = Alignment.Top,
    ) {
        InlyText(text = key, style = InlyTheme.typography.subheadline, color = InlyTheme.colors.textSecondary)
        InlyText(
            text = value,
            modifier = Modifier.weight(1f),
            style = InlyTheme.typography.subheadline,
            textAlign = TextAlign.End,
        )
    }
}

@InlyPreviews
@Composable
private fun InlyKeyValueRowPreview() {
    InlyPreviewSurface {
        InlyKeyValueRow(
            key = stringResource(R.string.settings_storage_title),
            value = stringResource(R.string.settings_storage_used),
        )
        InlyKeyValueRow(
            key = stringResource(R.string.settings_appearance_header),
            value = stringResource(
                R.string.settings_appearance_system_title,
                stringResource(R.string.settings_appearance_light_title),
            ),
        )
    }
}
