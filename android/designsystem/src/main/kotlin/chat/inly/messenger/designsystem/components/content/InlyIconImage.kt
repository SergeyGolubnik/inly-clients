/*
 * InlyIconImage.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: рисует иконку кита нужного размера и цвета; цвет по умолчанию — цвет содержимого окружения.
 * Зачем: экраны не подключают `Icon` из Material и не пишут идентификаторы картинок сами (правило R3).
 * Связи: иконки — InlyIcon; используют компоненты кита и экраны; аналог iOS — `Image(sova:)`.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Иконка кита. `contentDescription` — подпись для TalkBack из строк; `null` — иконка украшает текст рядом и
 * от TalkBack скрыта.
 */
@Composable
public fun InlyIconImage(
    icon: InlyIcon,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = InlySize.icon,
) {
    Icon(
        painter = painterResource(icon.resId),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        tint = tint,
    )
}

@InlyPreviews
@Composable
private fun InlyIconImagePreview() {
    InlyPreviewSurface {
        Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.m)) {
            InlyIconImage(icon = InlyIcon.START, contentDescription = null)
            InlyIconImage(icon = InlyIcon.GLASSES, contentDescription = null, tint = InlyTheme.colors.accent)
            InlyIconImage(icon = InlyIcon.TALK, contentDescription = null, size = InlySize.phaseSymbol)
        }
    }
}
