/*
 * InlySourceChip.kt
 * Inly Android · Кит «Sova» · Компоненты · Метки
 *
 * Что делает: чип-источник — нажимаемая капсула со значком ссылки и именем сайта.
 * Зачем: под ответом ассистента из интернета видно, откуда сведения, и источник открывается касанием.
 * Связи: используют карточки результатов «Разговора»; аналог iOS — InlySourceChip.swift.
 */

package chat.inly.messenger.designsystem.components.labels

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.minimumInteractiveComponentSize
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
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Чип-источник. `title` — имя сайта как есть; `onClickLabel` — что сделает касание, для TalkBack («Открывает
 * источник в браузере»), уже локализовано.
 */
@Composable
public fun InlySourceChip(title: String, onClickLabel: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // Цвет акцента: текст, значок и полупрозрачная заливка.
    val accent = InlyTheme.colors.accent
    // Зона нажатия — не меньше 48 dp, хотя сама капсула ниже.
    Box(
        modifier = modifier
            .clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
            .minimumInteractiveComponentSize(),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .background(color = accent.copy(alpha = InlyOpacity.chipFill), shape = InlyRadius.capsule)
                .padding(horizontal = InlySpacing.s, vertical = InlySpacing.xxs),
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InlyIconImage(icon = InlyIcon.LINK, contentDescription = null, tint = accent, size = InlySize.iconSmall)
            InlyText(text = title, style = InlyTheme.typography.caption2Semibold, color = accent, maxLines = 1)
        }
    }
}

@InlyPreviews
@Composable
private fun InlySourceChipPreview() {
    InlyPreviewSurface {
        InlySourceChip(
            title = stringResource(R.string.chat_attach_kindPhoto),
            onClickLabel = stringResource(R.string.common_action_next),
            onClick = {},
        )
    }
}
