/*
 * ChatMap.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: карта чата в цветах темы: плитки, точки, кнопки масштаба и сообщение, если карта не загрузилась.
 * Зачем: предпросмотр и просмотр используют одну карту (C-0118, ADR-106).
 * Связи: InlyTileMap (кит), MapTiles (:services); пользуются ChatLocationSheet и ChatLocationViewer.
 */

package chat.inly.messenger.features.communication.chat.views

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButtonStyle
import chat.inly.messenger.designsystem.components.map.InlyMapPoint
import chat.inly.messenger.designsystem.components.map.InlyMapState
import chat.inly.messenger.designsystem.components.map.InlyMapStyle
import chat.inly.messenger.designsystem.components.map.InlyTileMap
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyColors
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.services.maps.MapTiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Карта с точками [points].
 *
 * @param tiles плитки; `null` — без подложки.
 * @param description что на карте, для TalkBack.
 */
@Composable
internal fun ChatMap(
    points: List<InlyMapPoint>,
    tiles: MapTiles?,
    description: String,
    modifier: Modifier = Modifier,
    state: InlyMapState = remember { InlyMapState() },
) {
    val colors = InlyTheme.colors
    val style = InlyMapStyle(
        ground = colors.controlFill,
        accent = colors.accent,
        muted = colors.textSecondary,
        plate = colors.screenBackground,
        label = InlyTheme.typography.caption.copy(color = colors.textPrimary),
        dark = colors == InlyColors.dark,
    )
    Box(modifier = modifier) {
        InlyTileMap(
            state = state,
            points = points,
            style = style,
            description = description,
            attribution = tiles?.attribution.orEmpty(),
            load = { key -> tiles?.load(key.zoom, key.x, key.y)?.let { decode(it) } },
            modifier = Modifier.fillMaxSize(),
        )
        Column(
            modifier = Modifier.align(Alignment.TopEnd).padding(InlySpacing.s),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
        ) {
            InlyIconButton(
                icon = InlyIcon.ADD,
                contentDescription = stringResource(R.string.chat_location_zoomIn),
                onClick = { state.zoomBy(1.0) },
                style = InlyIconButtonStyle.BORDERED,
            )
            InlyIconButton(
                icon = InlyIcon.ZOOM_OUT,
                contentDescription = stringResource(R.string.chat_location_zoomOut),
                onClick = { state.zoomBy(-1.0) },
                style = InlyIconButtonStyle.BORDERED,
            )
        }
        if (state.unavailable) {
            InlyText(
                text = stringResource(R.string.chat_location_noMap),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(InlySpacing.s)
                    .widthIn(max = InlySize.mediaWidth)
                    .background(colors.screenBackground, InlyRadius.bannerShape)
                    .padding(InlySpacing.s),
                style = InlyTheme.typography.footnote,
            )
        }
    }
}

/** Картинка плитки; повреждённая — `null`. */
private suspend fun decode(bytes: ByteArray): ImageBitmap? = withContext(Dispatchers.Default) {
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}
