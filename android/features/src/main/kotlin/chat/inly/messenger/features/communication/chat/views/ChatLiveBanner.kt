/*
 * ChatLiveBanner.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: плашка под шапкой чата: в этом чате видят моё место, до какого времени, и кнопка «Остановить».
 * Зачем: идущая передача всегда заметна и прекращается одним нажатием (C-0118).
 * Связи: ChatScreen, ChatGeo; то же в шторке — LiveLocationNotifications.
 */

package chat.inly.messenger.features.communication.chat.views

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyLargeButton
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlySpacing
import java.util.Date

/** Плашка идущей трансляции до [until] (секунды Unix); [onStop] прекращает её. */
@Composable
internal fun ChatLiveBanner(until: Long, onStop: () -> Unit) {
    val time = DateFormat.getTimeFormat(LocalContext.current).format(Date(until * MILLIS))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(InlyTheme.colors.screenBackground)
            .background(InlyTheme.colors.accent.copy(alpha = InlyOpacity.bannerFill))
            .padding(horizontal = InlySpacing.l, vertical = InlySpacing.s),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InlyIconImage(icon = InlyIcon.LOCATION, contentDescription = null, tint = InlyTheme.colors.accent)
            InlyText(text = stringResource(R.string.chat_location_banner, time), style = InlyTheme.typography.callout)
        }
        InlyLargeButton(title = stringResource(R.string.chat_location_stop), onClick = onStop, primary = true)
    }
}

private const val MILLIS = 1_000L

@InlyPreviews
@Composable
private fun ChatLiveBannerPreview() {
    InlyPreviewSurface { ChatLiveBanner(until = 1_798_000_000L) {} }
}
