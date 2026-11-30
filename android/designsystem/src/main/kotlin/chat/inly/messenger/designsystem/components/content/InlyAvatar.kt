/*
 * InlyAvatar.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: круглый аватар — фото профиля (JPEG) или, если фото нет, инициалы на акцентной подложке; без имени и
 * фото — значок человека.
 * Зачем: «Чаты», «Мой QR», карточка контакта и профиль показывают людей одинаково (iOS 2.0, `InlyAvatar`).
 * Связи: используют экраны :features; фото приносит AvatarService (:services) как AvatarPhoto из :models.
 */

package chat.inly.messenger.designsystem.components.content

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.models.communication.AvatarPhoto
import java.io.ByteArrayInputStream

/**
 * Круглый аватар размера [size]. [photo] — фото; [initials] — запасные инициалы (пустые — значок человека). Для
 * TalkBack аватар скрыт: имя человека читает строка, в которой он стоит.
 */
@Composable
public fun InlyAvatar(
    initials: String,
    modifier: Modifier = Modifier,
    size: Dp = InlySize.avatarRow,
    photo: AvatarPhoto? = null,
) {
    // Палитра темы.
    val colors = InlyTheme.colors
    // Картинка из JPEG: декодируется один раз на фото; битый файл — запасной вид.
    val bitmap = remember(photo?.key) {
        photo?.let { BitmapFactory.decodeStream(ByteArrayInputStream(it.jpeg))?.asImageBitmap() }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.accent.copy(alpha = InlyOpacity.chipFill))
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.size(size),
                contentScale = ContentScale.Crop,
            )
            initials.isNotEmpty() -> InlyText(
                text = initials,
                style = if (size >= InlySize.avatarLarge) {
                    InlyTheme.typography.pageTitle
                } else {
                    InlyTheme.typography.headline
                },
                color = colors.accent,
                maxLines = 1,
            )
            else -> InlyIconImage(icon = InlyIcon.PERSON, contentDescription = null, tint = colors.accent)
        }
    }
}

@InlyPreviews
@Composable
private fun InlyAvatarPreview() {
    InlyPreviewSurface {
        InlyAvatar(initials = "AB")
        InlyAvatar(initials = "", size = InlySize.avatarLarge)
        InlyAvatar(initials = "AB", size = InlySize.avatarLarge)
    }
}
