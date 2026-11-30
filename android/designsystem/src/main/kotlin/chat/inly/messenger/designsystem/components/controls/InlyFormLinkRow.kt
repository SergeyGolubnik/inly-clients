/*
 * InlyFormLinkRow.kt
 * Inly Android · Кит «Sova» · Компоненты · Управление
 *
 * Что делает: строка формы «иконка + подпись» цвета акцента: открывает следующий экран (стрелка справа) или
 * ссылку вне приложения (значок «открыть снаружи»).
 * Зачем: пункты настроек («Как пользоваться», «Политика», «Оценить») выглядят и нажимаются одинаково.
 * Связи: используют экраны настроек; ссылку открывает системный обработчик; аналог iOS — InlyFormLinkRow.swift.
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
import androidx.compose.ui.platform.LocalUriHandler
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

/** Строка формы с действием: нажатие вызывает `onClick` (обычно — переход на следующий экран). */
@Composable
public fun InlyFormLinkRow(title: String, icon: InlyIcon, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FormRow(title = title, icon = icon, trailing = InlyIcon.CHEVRON, onClick = onClick, modifier = modifier)
}

/** Строка формы со ссылкой: нажатие открывает адрес `url` вне приложения. */
@Composable
public fun InlyFormLinkRow(title: String, icon: InlyIcon, url: String, modifier: Modifier = Modifier) {
    // Системный обработчик ссылок: открывает адрес в браузере или подходящем приложении.
    val uriHandler = LocalUriHandler.current
    FormRow(
        title = title,
        icon = icon,
        trailing = InlyIcon.OPEN_EXTERNAL,
        onClick = { uriHandler.openUri(url) },
        modifier = modifier,
    )
}

/** Общая раскладка строки: иконка, подпись на всю ширину, значок справа. */
@Composable
private fun FormRow(title: String, icon: InlyIcon, trailing: InlyIcon, onClick: () -> Unit, modifier: Modifier) {
    // Палитра темы: строка — цвета акцента, значок справа — вторичного.
    val colors = InlyTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.formRow)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyIconImage(icon = icon, contentDescription = null, tint = colors.accent)
        InlyText(text = title, modifier = Modifier.weight(1f), color = colors.accent)
        InlyIconImage(icon = trailing, contentDescription = null, tint = colors.textSecondary)
    }
}

@InlyPreviews
@Composable
private fun InlyFormLinkRowPreview() {
    InlyPreviewSurface {
        InlyFormLinkRow(title = stringResource(R.string.common_screen_settings), icon = InlyIcon.GUIDE, onClick = {})
        InlyFormLinkRow(
            title = stringResource(R.string.common_link_privacy),
            icon = InlyIcon.PRIVACY,
            url = "https://example.com/privacy",
        )
    }
}
