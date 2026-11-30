/*
 * InlyOverlineHeader.kt
 * Inly Android · Кит «Sova» · Компоненты · Текст
 *
 * Что делает: надзаголовок секции ПРОПИСНЫМИ вторичным цветом с необязательным дополнением справа.
 * Зачем: секции экрана («ДИАЛОГ», «ЗАМЕТКИ») озаглавлены одинаково; справа — действие секции («Очистить»).
 * Связи: используют экраны и каталог кита; аналог iOS — InlyOverlineHeader.swift.
 */

package chat.inly.messenger.designsystem.components.text

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.toUpperCase
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme

/**
 * Надзаголовок секции. `title` уже локализован и показывается прописными; `trailing` — дополнение справа
 * (обычно тихая кнопка). Для TalkBack строка — заголовок.
 */
@Composable
public fun InlyOverlineHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        InlyText(
            text = title.toUpperCase(Locale.current),
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
            style = InlyTheme.typography.captionBold,
            color = InlyTheme.colors.textSecondary,
        )
        trailing?.invoke()
    }
}

@InlyPreviews
@Composable
private fun InlyOverlineHeaderPreview() {
    InlyPreviewSurface {
        InlyOverlineHeader(title = stringResource(R.string.settings_storage_title))
        InlyOverlineHeader(title = stringResource(R.string.settings_notifications_header)) {
            InlyQuietButton(
                title = stringResource(R.string.common_action_close),
                onClick = {},
                style = InlyTheme.typography.caption,
            )
        }
    }
}
