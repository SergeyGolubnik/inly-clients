/*
 * InlyVideoTile.kt
 * Inly Android · Кит «Sova» · Компоненты · Звонок
 *
 * Что делает: своя камера в углу экрана звонка — вертикальная плитка с картинкой и круглой кнопкой «Сменить камеру»
 * в нижнем углу.
 * Зачем: пока идёт разговор, человек видит, что уходит собеседнику, и может переключить камеру одним касанием (как
 * `InlyVideoTile` на iOS).
 * Связи: рисует CallScreen; картинка — InlyVideoSurface; иконка — InlyIcon.REFRESH.
 */

package chat.inly.messenger.designsystem.components.call

import android.content.Context
import android.graphics.Color
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Плитка своей камеры.
 *
 * @param createView создаёт `View` картинки.
 * @param releaseView освобождает `View`.
 * @param flipTitle подпись кнопки «Сменить камеру» (озвучивает TalkBack).
 * @param onFlip переключить фронтальную и основную камеру.
 */
@Composable
public fun InlyVideoTile(
    createView: (Context) -> View,
    releaseView: (View) -> Unit,
    flipTitle: String,
    onFlip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Палитра темы: рамка плитки и подложка кнопки.
    val colors = InlyTheme.colors
    Box(
        modifier = modifier
            .size(InlySize.videoTileWidth, InlySize.videoTileHeight)
            .clip(InlyRadius.cardShape)
            .border(BorderStroke(InlySize.hairline, colors.surfaceCardStroke), InlyRadius.cardShape),
    ) {
        InlyVideoSurface(
            createView = createView,
            releaseView = releaseView,
            modifier = Modifier.size(InlySize.videoTileWidth, InlySize.videoTileHeight),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(InlySpacing.s)
                .size(InlySize.buttonCompact)
                .clip(CircleShape)
                .background(colors.screenBackground.copy(alpha = InlyOpacity.partial))
                .clickable(role = Role.Button, onClick = onFlip)
                .semantics {
                    contentDescription = flipTitle
                    role = Role.Button
                },
            contentAlignment = Alignment.Center,
        ) {
            InlyIconImage(icon = InlyIcon.REFRESH, contentDescription = null, tint = colors.textPrimary)
        }
    }
}

@InlyPreviews
@Composable
private fun InlyVideoTilePreview() {
    InlyPreviewSurface {
        InlyVideoTile(
            createView = { context -> View(context).apply { setBackgroundColor(Color.DKGRAY) } },
            releaseView = {},
            flipTitle = "Flip camera",
            onFlip = {},
        )
    }
}
