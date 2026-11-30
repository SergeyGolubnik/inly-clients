/*
 * InlyDestructiveFormRow.kt
 * Inly Android · Кит «Sova» · Компоненты · Управление
 *
 * Что делает: строка формы «иконка + подпись» для необратимого действия — цветом ошибки.
 * Зачем: «Удалить мои данные» заметно отличается от обычных пунктов; нажатие обычно показывает подтверждение.
 * Связи: используют экраны настроек; аналог iOS — InlyDestructiveFormRow.swift.
 */

package chat.inly.messenger.designsystem.components.controls

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Строка формы с необратимым действием. `title` уже локализован. */
@Composable
public fun InlyDestructiveFormRow(title: String, icon: InlyIcon, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // Цвет ошибки: иконка и подпись.
    val error = InlyTheme.colors.error
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.formRow)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyIconImage(icon = icon, contentDescription = null, tint = error)
        InlyText(text = title, modifier = Modifier.weight(1f), color = error)
    }
}

@InlyPreviews
@Composable
private fun InlyDestructiveFormRowPreview() {
    InlyPreviewSurface {
        InlyDestructiveFormRow(
            title = stringResource(R.string.common_action_delete),
            icon = InlyIcon.DELETE,
            onClick = {},
        )
    }
}
