/*
 * InlyCardHeader.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: заголовок карточки — иконка и подпись `headline`, справа необязательное дополнение.
 * Зачем: карточки озаглавлены одинаково; справа — действие карточки (обновить маршрут).
 * Связи: используют карточки экранов; аналог iOS — InlyCardHeader.swift.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Заголовок карточки. `title` уже локализован; `trailing` — дополнение справа (обычно кнопка-иконка). */
@Composable
public fun InlyCardHeader(
    title: String,
    icon: InlyIcon,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyIconImage(icon = icon, contentDescription = null)
        InlyText(
            text = title,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
            style = InlyTheme.typography.headline,
        )
        trailing?.invoke()
    }
}

@InlyPreviews
@Composable
private fun InlyCardHeaderPreview() {
    InlyPreviewSurface {
        InlyCardHeader(title = stringResource(R.string.settings_storage_title), icon = InlyIcon.GLASSES)
        InlyCardHeader(title = stringResource(R.string.settings_calls_header), icon = InlyIcon.HEADSET) {
            InlyIconButton(
                icon = InlyIcon.REFRESH,
                contentDescription = stringResource(R.string.common_action_dismissError_accessibility),
                onClick = {},
            )
        }
    }
}
