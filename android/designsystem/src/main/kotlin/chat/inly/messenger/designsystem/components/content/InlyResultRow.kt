/*
 * InlyResultRow.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: строка результата инструмента — значок, название с пояснением, значение справа (цена, расстояние)
 * и кнопка-иконка.
 * Зачем: карточки результатов ассистента (места рядом, цены, источники) состоят из одинаковых строк.
 * Связи: кнопка — InlyResultRowButton и InlyIconButton; аналог iOS — InlyResultRow.swift.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButtonStyle
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Настройка шрифта OpenType «табличные цифры»: цены и расстояния в столбце стоят ровно. */
private const val TABULAR_DIGITS = "tnum"

/**
 * Строка результата. Все тексты готовы у вызывающего; `icon`, `detail`, `value` и `button` необязательны.
 * `buttonStyle`: главное действие строки (маршрут) — в капсуле, второстепенное (ссылка) — лёгкая иконка.
 */
@Composable
public fun InlyResultRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: InlyIcon? = null,
    detail: String? = null,
    value: String? = null,
    button: InlyResultRowButton? = null,
    buttonStyle: InlyIconButtonStyle = InlyIconButtonStyle.BORDERED,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(modifier = Modifier.width(InlySize.iconColumn), contentAlignment = Alignment.Center) {
                InlyIconImage(icon = icon, contentDescription = null, tint = InlyTheme.colors.accent)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs)) {
            InlyText(text = title, style = InlyTheme.typography.subheadlineEmphasized)
            if (detail != null) {
                InlyText(text = detail, style = InlyTheme.typography.caption, color = InlyTheme.colors.textSecondary)
            }
        }
        if (value != null) {
            InlyText(
                text = value,
                style = InlyTheme.typography.headline.copy(fontFeatureSettings = TABULAR_DIGITS),
                color = InlyTheme.colors.accent,
                maxLines = 1,
            )
        }
        if (button != null) {
            InlyIconButton(
                icon = button.icon,
                contentDescription = button.label,
                onClick = button.onClick,
                style = buttonStyle,
            )
        }
    }
}

@InlyPreviews
@Composable
private fun InlyResultRowPreview() {
    InlyPreviewSurface {
        InlyResultRow(
            title = stringResource(R.string.chat_list_title),
            icon = InlyIcon.PLACES,
            detail = stringResource(R.string.chat_list_archiveTitle),
            value = stringResource(R.string.paywall_pack_bonus, 20),
            button = InlyResultRowButton(
                icon = InlyIcon.DIRECTIONS,
                label = stringResource(R.string.common_action_next),
                onClick = {},
            ),
        )
        InlyResultRow(
            title = stringResource(R.string.chat_attach_kindPhoto),
            button = InlyResultRowButton(
                icon = InlyIcon.LINK,
                label = stringResource(R.string.common_action_next),
                onClick = {},
            ),
            buttonStyle = InlyIconButtonStyle.PLAIN,
        )
    }
}
