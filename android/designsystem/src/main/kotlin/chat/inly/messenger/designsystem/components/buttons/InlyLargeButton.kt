/*
 * InlyLargeButton.kt
 * Inly Android · Кит · Кнопки
 *
 * Что делает: большая кнопка с многострочной подписью и необязательной иконкой.
 * Зачем: при увеличении шрифта кнопка растёт вместе с подписью, а TalkBack может назвать адресата действия.
 * Связи: простой режим, карточки чатов, быстрые действия.
 */

package chat.inly.messenger.designsystem.components.buttons

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Действие [title] с переносом текста. Для повторяющихся кнопок [label] уточняет адресата. */
@Composable
public fun InlyLargeButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: InlyIcon? = null,
    primary: Boolean = false,
    label: String? = null,
    enabled: Boolean = true,
) {
    // Основная кнопка контрастна в обеих темах, у дополнительных действий нейтральная подложка.
    val colors = InlyTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.buttonHero)
            .semantics { if (label != null) contentDescription = label },
        shape = InlyRadius.cardShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) colors.accent else colors.controlFill,
            contentColor = if (primary) colors.onAccent else colors.textPrimary,
        ),
        contentPadding = PaddingValues(horizontal = InlySpacing.m, vertical = InlySpacing.s),
    ) {
        if (icon != null) {
            InlyIconImage(icon = icon, contentDescription = null, size = InlySize.iconLarge)
            Spacer(modifier = Modifier.width(InlySpacing.s))
        }
        InlyText(text = title, style = InlyTheme.typography.screenTitle, textAlign = TextAlign.Center)
    }
}

@InlyPreviews
@Composable
private fun InlyLargeButtonPreview() {
    InlyPreviewSurface {
        InlyLargeButton(title = stringResource(R.string.call_setup_call), onClick = {}, icon = InlyIcon.CALL)
    }
}
