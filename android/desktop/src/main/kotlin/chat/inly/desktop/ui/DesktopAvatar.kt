/*
 * DesktopAvatar.kt
 * Inly · Десктоп · Аватары контактов
 *
 * Что делает: круглый аватар контакта на десктопе — фото собеседника в Inly, а если фото нет или оно битое, буквы
 * имени на подложке кита; размер приходит токеном кита.
 * Зачем: в списке чатов и в шапке переписки видно, кто это, — как на телефоне (кит InlyAvatar), но без Android API:
 * `BitmapFactory` на десктопе нет, JPEG декодирует `loadImageBitmap` из Compose Desktop.
 * Связи: рисуют ChatListPane и ChatPane; фото приносит DesktopAppState.photos (`AvatarPhoto` из :models), буквы —
 * `AvatarInitials.of` из :models.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.communication.AvatarInitials
import chat.inly.messenger.models.communication.AvatarPhoto
import java.io.ByteArrayInputStream

/**
 * Круглый аватар размера [size]: фото [photo], иначе буквы имени [name] на подложке кита.
 * Для чтения с экрана аватар скрыт: имя читает строка, в которой он стоит (как в ките InlyAvatar).
 */
@Composable
fun DesktopAvatar(
    name: String,
    photo: AvatarPhoto?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    // Палитра и шрифты кита.
    val colors = InlyDesktop.colors
    // Буквы имени: до двух, прописными (телефонная аватарка считает их так же).
    val initials = remember(name) { AvatarInitials.of(name) }
    // Картинка из JPEG: декодируется один раз на версию фото; битый файл — запасные буквы.
    val bitmap: ImageBitmap? = remember(photo?.key) {
        photo?.let { value ->
            runCatching { ByteArrayInputStream(value.jpeg).use { stream -> loadImageBitmap(stream) } }.getOrNull()
        }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.accent.copy(alpha = InlyOpacity.chipFill))
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.size(size),
                contentScale = ContentScale.Crop,
            )
        } else if (initials.isNotEmpty()) {
            Text(
                text = initials,
                // Буквы растут вместе с кругом (C-0063): на экране звонка 120 dp буквы шапки терялись.
                style = InlyDesktop.typography.style(InlyTextStyle.HEADLINE)
                    .copy(fontSize = with(LocalDensity.current) { (size * LETTER_SHARE).toSp() }),
                color = colors.accent,
                maxLines = 1,
            )
        }
    }
}

/** Высота букв — доля стороны круга аватарки. */
private const val LETTER_SHARE = 0.38f
