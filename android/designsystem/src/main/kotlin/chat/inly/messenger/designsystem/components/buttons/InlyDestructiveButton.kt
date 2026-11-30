/*
 * InlyDestructiveButton.kt
 * Inly Android · Кит «Sova» · Компоненты · Кнопки
 *
 * Что делает: главная кнопка остановки — та же капсула, но кораллом.
 * Зачем: «Стоп» и «Завершить разговор» отличаются от «Начать» цветом, а не формой.
 * Связи: обёртка над InlyPrimaryButton с тоном `USER`; аналог iOS — `.buttonStyle(.inlyDestructive)`.
 */

package chat.inly.messenger.designsystem.components.buttons

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyTone

/** Главная кнопка остановки или опасного действия (коралл). `title` уже локализован. */
@Composable
public fun InlyDestructiveButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: InlyIcon? = null,
    size: InlyButtonSize = InlyButtonSize.HERO,
    enabled: Boolean = true,
) {
    InlyPrimaryButton(
        title = title,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        size = size,
        tone = InlyTone.USER,
        enabled = enabled,
    )
}

@InlyPreviews
@Composable
private fun InlyDestructiveButtonPreview() {
    InlyPreviewSurface {
        InlyDestructiveButton(title = stringResource(R.string.common_action_delete), onClick = {}, icon = InlyIcon.STOP)
        InlyDestructiveButton(
            title = stringResource(R.string.common_action_close),
            onClick = {},
            size = InlyButtonSize.COMPACT,
        )
    }
}
